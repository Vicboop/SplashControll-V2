package com.splashcontroll.v2.ui.screens

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TIMER_DISTANCES = listOf(25, 50, 75, 100, 150, 200, 400, 800, 1500)
private val TIMER_STYLES = listOf("Freestyle", "Backstroke", "Breaststroke", "Butterfly", "Medley")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerV2Screen(
    uiState: SplashUiState,
    viewModel: SplashViewModel,
    preselectedGroupId: String?,
    onConsumePreselectedGroup: () -> Unit,
    onOpenAthleteRecord: (athleteId: String, style: String, meters: Int) -> Unit,
    onOpenPaceCalculator: () -> Unit,
    onOpenWorkouts: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val prefs by AppPreferencesStore.prefs.collectAsState()
    val userId = uiState.user?.id.orEmpty()

    val snackbarHostState = remember { SnackbarHostState() }

    var lanes by remember(userId) {
        mutableStateOf(
            TimerV2Persistence.restore(context, userId)
                ?: listOf(StopwatchLane(id = 1))
        )
    }
    var workingGroupId by remember { mutableStateOf<String?>(null) }
    var isRaceMode by remember { mutableStateOf(false) }
    var poolMeters by remember(prefs.defaultPoolMeters) { mutableIntStateOf(prefs.defaultPoolMeters) }
    var waveIntervalSec by remember { mutableIntStateOf(0) }
    var restTargetSec by remember { mutableIntStateOf(0) }
    var sharedStyle by remember { mutableStateOf("Freestyle") }
    var sharedDistance by remember { mutableIntStateOf(100) }
    var sessionTitle by remember { mutableStateOf("") }
    var sessionComment by remember { mutableStateOf("") }

    // Popups & Sheets (NEVER auto-opened while any timer is counting!)
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    var removeLaneConfirm by remember { mutableStateOf<StopwatchLane?>(null) }
    var pickerLaneId by remember { mutableStateOf<Int?>(null) }
    var assignBeforeSaveLaneId by remember { mutableStateOf<Int?>(null) }
    var customDistanceLaneId by remember { mutableStateOf<Int?>(null) }
    var deleteSessionCandidate by remember { mutableStateOf<AuthRepository.TimerTrainingSession?>(null) }

    // Team schedule detection & import popup state
    var teamToImport by remember { mutableStateOf<AuthRepository.TrainingGroup?>(null) }
    var scheduledPromptMatch by remember { mutableStateOf<ScheduledGroupMatch?>(null) }
    var handledScheduleKeys by remember { mutableStateOf(setOf<String>()) }

    val anyLaneRunning = lanes.any { it.phase == LanePhase.RUNNING }
    val hasActiveLane = lanes.any { it.phase == LanePhase.RUNNING || it.phase == LanePhase.RESTING }

    // Inform ViewModel so global popups (like auto-updater) NEVER appear while timers are counting!
    LaunchedEffect(anyLaneRunning) {
        viewModel.setAnyTimerRunning(anyLaneRunning)
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.setAnyTimerRunning(false) }
    }

    // Apply preselected group when jumping from Dashboard/Calendar/Groups -> open import popup if idle
    LaunchedEffect(preselectedGroupId, uiState.groups) {
        if (!preselectedGroupId.isNullOrBlank()) {
            workingGroupId = preselectedGroupId
            val grp = uiState.groups.firstOrNull { it.id == preselectedGroupId }
            if (grp != null && !anyLaneRunning) {
                teamToImport = grp
            }
            onConsumePreselectedGroup()
        }
    }

    // Automatic schedule detection: pre-select team & ask whether to import (NEVER popup while counting!)
    LaunchedEffect(uiState.groups, anyLaneRunning) {
        if (uiState.groups.isEmpty()) return@LaunchedEffect
        val match = findScheduledGroupNow(uiState.groups) ?: return@LaunchedEffect
        if (workingGroupId == null) {
            workingGroupId = match.group.id
        }
        if (match.slotKey !in handledScheduleKeys) {
            if (anyLaneRunning) {
                // Only compact bottom snackbar while counting!
                handledScheduleKeys = handledScheduleKeys + match.slotKey
                val res = snackbarHostState.showSnackbar(
                    message = "Horário de ${match.group.name} (${match.slot.time})",
                    actionLabel = "Importar",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    teamToImport = match.group
                }
            } else {
                handledScheduleKeys = handledScheduleKeys + match.slotKey
                scheduledPromptMatch = match
            }
        }
    }

    // Apply active workout block parameters automatically to idle lanes
    val activeBlock = uiState.activeWorkoutRun?.currentBlock
    LaunchedEffect(activeBlock?.id, uiState.activeWorkoutRun?.currentBlockIndex) {
        if (activeBlock != null) {
            sharedStyle = activeBlock.style
            sharedDistance = activeBlock.distanceMeters
            restTargetSec = activeBlock.restSeconds
            sessionTitle = "${activeBlock.category.labelPt} · ${activeBlock.reps}×${activeBlock.distanceMeters}m (${activeBlock.zone.code})"
            sessionComment = activeBlock.notes
            val next = lanes.map { l ->
                if (l.phase == LanePhase.IDLE) l.copy(style = activeBlock.style, distanceMeters = activeBlock.distanceMeters) else l
            }
            lanes = next
            TimerV2Persistence.saveAsync(context, userId, next)
        }
    }

    // Keep screen awake while active
    DisposableEffect(hasActiveLane, prefs.keepScreenOnTimer) {
        val window = (context as? Activity)?.window
        if (hasActiveLane && prefs.keepScreenOnTimer) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Isolated 50ms clock tick + audio cues
    val nowRealtimeState = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val alertedRestLanes = remember { mutableStateOf(setOf<Int>()) }
    val lastWaveTickSecByLane = remember { mutableStateMapOf<Int, Int>() }

    LaunchedEffect(hasActiveLane, restTargetSec, prefs.soundEnabled, prefs.hapticsEnabled) {
        if (hasActiveLane) {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                nowRealtimeState.longValue = now

                lanes.forEach { l ->
                    if (l.isWaitingForWave(now)) {
                        val sec = l.waveCountdownSec(now)
                        val prev = lastWaveTickSecByLane[l.id]
                        if (sec in 1..3 && sec != prev) {
                            lastWaveTickSecByLane[l.id] = sec
                            if (prefs.soundEnabled) TimerAudioFeedback.playCountdownTick()
                        }
                    } else if (l.phase == LanePhase.RUNNING && l.waveStartAtRealtimeMs > 0L && lastWaveTickSecByLane.containsKey(l.id)) {
                        lastWaveTickSecByLane.remove(l.id)
                        if (prefs.soundEnabled) TimerAudioFeedback.playStartBeep()
                        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }

                    if (l.phase == LanePhase.RESTING && restTargetSec > 0) {
                        if (l.currentRestMillis(now) >= restTargetSec * 1000L && l.id !in alertedRestLanes.value) {
                            alertedRestLanes.value = alertedRestLanes.value + l.id
                            if (prefs.soundEnabled) TimerAudioFeedback.playRestCompleteBeep()
                            if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    } else if (l.id in alertedRestLanes.value) {
                        alertedRestLanes.value = alertedRestLanes.value - l.id
                    }
                }
                delay(50L)
            }
        } else {
            nowRealtimeState.longValue = SystemClock.elapsedRealtime()
            alertedRestLanes.value = emptySet()
            lastWaveTickSecByLane.clear()
        }
    }

    fun buzzAndBeep(isLap: Boolean = false) {
        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (prefs.soundEnabled) {
            if (isLap) TimerAudioFeedback.playLapBeep() else TimerAudioFeedback.playStartBeep()
        }
    }

    fun updateLanes(transform: (List<StopwatchLane>) -> List<StopwatchLane>) {
        val next = transform(lanes)
        lanes = next
        TimerV2Persistence.saveAsync(context, userId, next)
    }

    val athletesById = remember(uiState.athletes) { uiState.athletes.associateBy { it.id } }
    val groupsById = remember(uiState.groups) { uiState.groups.associateBy { it.id } }

    val duplicateAthleteIds = remember(lanes) {
        lanes.filter { it.targetType == LaneTargetType.ATHLETES }
            .flatMap { it.athleteIds }
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    }

    val scopedAthletes = remember(uiState.athletes, workingGroupId, groupsById) {
        val g = workingGroupId?.let { groupsById[it] }
        if (g != null) {
            val idSet = g.athleteIds.toSet()
            uiState.athletes.filter { it.id in idSet }
        } else uiState.athletes
    }

    fun targetLabelFor(lane: StopwatchLane): String = when (lane.targetType) {
        LaneTargetType.ATHLETES -> {
            if (lane.athleteIds.isEmpty()) "Associar atleta…"
            else lane.athleteIds.mapNotNull { athletesById[it]?.name?.substringBefore(" ") }
                .joinToString(", ")
                .ifBlank { "${lane.athleteIds.size} atletas" }
        }
        LaneTargetType.GROUP -> groupsById[lane.targetGroupId]?.name ?: "Grupo"
        LaneTargetType.SUBGROUP -> {
            val g = groupsById[lane.targetGroupId]
            val sg = g?.subGroups?.firstOrNull { it.id == lane.targetSubGroupId }
            if (g != null && sg != null) "${g.name} · ${sg.name}" else "Sub-grupo"
        }
    }

    suspend fun persistSingleLane(lane: StopwatchLane, elapsedMs: Long, restMs: Long, refreshAfter: Boolean): String {
        val formattedTime = formatMillisToSwimTime(elapsedMs)
        val distText = "${lane.distanceMeters}m"
        val lapsText = lane.formatLapsForSave(poolMeters)
        val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        val title = lane.title.ifBlank { sessionTitle }
        val comment = lane.comment.ifBlank { sessionComment }
        var pbAthletes = emptySet<String>()

        if (lane.targetType == LaneTargetType.ATHLETES && lane.athleteIds.isNotEmpty()) {
            if (isRaceMode) {
                lane.athleteIds.forEach { aId ->
                    viewModel.saveRaceTime(
                        athleteId = aId,
                        style = lane.style,
                        distance = distText,
                        time = formattedTime,
                        title = title.ifBlank { "Prova cronometrada" },
                        comment = comment,
                        refreshAfter = false
                    )
                }
            } else {
                viewModel.saveTrainingTime(
                    athleteIds = lane.athleteIds,
                    style = lane.style,
                    distance = distText,
                    time = formattedTime,
                    date = today,
                    title = title,
                    comment = comment,
                    laps = lapsText,
                    refreshAfter = false,
                    onRecordsSaved = { pbAthletes = it }
                )
            }
        }

        val session = AuthRepository.TimerTrainingSession(
            date = today,
            targetLabel = targetLabelFor(lane),
            targetType = when (lane.targetType) {
                LaneTargetType.ATHLETES -> "athletes"
                LaneTargetType.GROUP -> "group"
                LaneTargetType.SUBGROUP -> "subgroup"
            },
            athleteIds = if (lane.targetType == LaneTargetType.ATHLETES) lane.athleteIds else emptyList(),
            style = lane.style,
            distance = distText,
            time = formattedTime,
            restTime = if (restMs > 0L) formatMillisToSwimTime(restMs) else "",
            laps = lapsText,
            title = title,
            comment = comment,
            groupId = lane.targetGroupId ?: workingGroupId.orEmpty()
        )
        viewModel.saveTimerTrainingSession(session, refreshAfter = refreshAfter)

        return if (pbAthletes.isNotEmpty()) {
            val names = pbAthletes.mapNotNull { athletesById[it]?.name?.substringBefore(" ") }.joinToString(", ")
            "Novo PB: $names · $distText ($formattedTime)!"
        } else {
            "Guardado: ${targetLabelFor(lane)} · $formattedTime"
        }
    }

    /**
     * Rule: After RESTING (or after saving a completed rep), starting the stopwatch ALWAYS begins from 00.00!
     */
    fun startLane(laneId: Int, delayMs: Long = 0L) {
        val now = SystemClock.elapsedRealtime()
        buzzAndBeep(isLap = false)
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId) l
                else {
                    val freshStart = l.phase == LanePhase.RESTING || l.phase == LanePhase.IDLE || l.isCurrentTimeSaved
                    val startAt = now + delayMs
                    l.copy(
                        phase = LanePhase.RUNNING,
                        baseElapsedMillis = if (freshStart) 0L else l.baseElapsedMillis,
                        startedAtRealtimeMs = startAt,
                        waveStartAtRealtimeMs = if (delayMs > 0L) startAt else 0L,
                        baseRestMillis = 0L,
                        restStartedAtRealtimeMs = 0L,
                        lastSavedElapsedMillis = if (freshStart) 0L else l.lastSavedElapsedMillis,
                        isCurrentTimeSaved = false,
                        laps = if (freshStart) emptyList() else l.laps
                    )
                }
            }
        }
    }

    fun pauseLane(laneId: Int) {
        val now = SystemClock.elapsedRealtime()
        buzzAndBeep(isLap = true)
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId || l.phase != LanePhase.RUNNING) l
                else l.copy(
                    phase = LanePhase.PAUSED,
                    baseElapsedMillis = l.currentElapsedMillis(now),
                    startedAtRealtimeMs = 0L,
                    waveStartAtRealtimeMs = 0L
                )
            }
        }
    }

    fun recordLap(laneId: Int) {
        val now = SystemClock.elapsedRealtime()
        buzzAndBeep(isLap = true)
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId || l.phase != LanePhase.RUNNING || l.isWaitingForWave(now)) l
                else {
                    val cum = l.currentElapsedMillis(now)
                    val prev = l.laps.lastOrNull()?.cumulativeMillis ?: 0L
                    val split = (cum - prev).coerceAtLeast(0L)
                    l.copy(laps = l.laps + LaneLap(cumulativeMillis = cum, splitMillis = split))
                }
            }
        }
    }

    fun startRest(laneId: Int) {
        val now = SystemClock.elapsedRealtime()
        buzzAndBeep(isLap = true)
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId) l
                else {
                    val cum = l.currentElapsedMillis(now)
                    val prev = l.laps.lastOrNull()?.cumulativeMillis ?: 0L
                    val nextLaps = if (cum > prev) l.laps + LaneLap(cumulativeMillis = cum, splitMillis = cum - prev) else l.laps
                    l.copy(
                        phase = LanePhase.RESTING,
                        baseElapsedMillis = cum,
                        startedAtRealtimeMs = 0L,
                        waveStartAtRealtimeMs = 0L,
                        baseRestMillis = 0L,
                        restStartedAtRealtimeMs = now,
                        laps = nextLaps
                    )
                }
            }
        }
    }

    fun resetLane(laneId: Int) {
        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId) l
                else l.copy(
                    phase = LanePhase.IDLE,
                    baseElapsedMillis = 0L,
                    startedAtRealtimeMs = 0L,
                    baseRestMillis = 0L,
                    restStartedAtRealtimeMs = 0L,
                    waveStartAtRealtimeMs = 0L,
                    lastSavedElapsedMillis = 0L,
                    isCurrentTimeSaved = false,
                    laps = emptyList()
                )
            }
        }
    }

    /**
     * Rules:
     * 1. If no athlete/group is associated, prompt to associate before saving (compact bottom bar if other lanes are running).
     * 2. When saving, DO NOT erase the displayed time — keep it visible until starting a new timer!
     */
    fun performSaveLane(lane: StopwatchLane) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = lane.currentElapsedMillis(now)
        if (elapsed <= 0L) return

        if (!lane.hasAssignedTarget()) {
            val otherRunning = lanes.any { it.id != lane.id && it.phase == LanePhase.RUNNING }
            if (otherRunning) {
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Associa um atleta à pista antes de guardar.",
                        actionLabel = "Associar",
                        duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        assignBeforeSaveLaneId = lane.id
                    }
                }
            } else {
                assignBeforeSaveLaneId = lane.id
            }
            return
        }

        val restMs = lane.currentRestMillis(now)
        buzzAndBeep(isLap = false)
        // Keep the saved swim time visible (lastSavedElapsedMillis & baseElapsedMillis) while starting REST!
        updateLanes { list ->
            list.map { l ->
                if (l.id != lane.id) l
                else l.copy(
                    phase = LanePhase.RESTING,
                    baseElapsedMillis = elapsed,
                    startedAtRealtimeMs = 0L,
                    waveStartAtRealtimeMs = 0L,
                    baseRestMillis = 0L,
                    restStartedAtRealtimeMs = now,
                    lastSavedElapsedMillis = elapsed,
                    isCurrentTimeSaved = true
                )
            }
        }
        scope.launch {
            val msg = persistSingleLane(lane, elapsed, restMs, refreshAfter = true)
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    val useTwoColGrid = prefs.timerTwoColumnGrid && lanes.size >= 2
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val edgeThresholdPx = with(density) { 72.dp.toPx() }
    val maxScrollStepPx = with(density) { 14.dp.toPx() }
    val gridSwapYThresholdPx = with(density) { 90.dp.toPx() }
    val gridSwapXThresholdPx = with(density) { 80.dp.toPx() }

    var draggingLaneId by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragPointerY by remember { mutableFloatStateOf(-1f) }

    val latestLanes by rememberUpdatedState(lanes)
    val latestWorkingGroupId by rememberUpdatedState(workingGroupId)
    val latestHapticsEnabled by rememberUpdatedState(prefs.hapticsEnabled)

    fun moveLane(fromIndex: Int, toIndex: Int) {
        val current = latestLanes
        val reordered = moveItemInList(current, fromIndex, toIndex)
        if (reordered === current) return
        lanes = reordered
        TimerV2Persistence.saveAsync(context, userId, reordered)
        val groupId = latestWorkingGroupId
        if (groupId != null) {
            val orderedAthleteIds = reordered
                .filter { it.targetType == LaneTargetType.ATHLETES && it.athleteIds.size == 1 }
                .map { it.athleteIds.first() }
                .distinct()
            if (orderedAthleteIds.isNotEmpty()) {
                TeamLaneMemoryStore.saveOrder(context, groupId, orderedAthleteIds)
            }
        }
    }

    fun checkAndSwapSingleColumn(draggedId: Int) {
        val currentList = latestLanes
        val fromIdx = currentList.indexOfFirst { it.id == draggedId }
        if (fromIdx == -1) return
        val visible = listState.layoutInfo.visibleItemsInfo
        val draggedInfo = visible.firstOrNull { it.key == draggedId } ?: return
        val draggedCenterY = draggedInfo.offset + draggedInfo.size / 2f + dragOffsetY

        if (fromIdx > 0) {
            val prevId = currentList[fromIdx - 1].id
            val prevInfo = visible.firstOrNull { it.key == prevId }
            if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
                val delta = draggedInfo.offset - prevInfo.offset
                moveLane(fromIdx, fromIdx - 1)
                dragOffsetY += delta
                if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                return
            }
        }
        if (fromIdx < currentList.lastIndex) {
            val nextId = currentList[fromIdx + 1].id
            val nextInfo = visible.firstOrNull { it.key == nextId }
            if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
                val delta = (nextInfo.offset - draggedInfo.offset) + (nextInfo.size - draggedInfo.size)
                moveLane(fromIdx, fromIdx + 1)
                dragOffsetY -= delta
                if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun checkAndSwapGrid(draggedId: Int) {
        val currentList = latestLanes
        val fromIdx = currentList.indexOfFirst { it.id == draggedId }
        if (fromIdx == -1) return

        when {
            dragOffsetY < -gridSwapYThresholdPx && fromIdx >= 2 -> {
                moveLane(fromIdx, fromIdx - 2)
                dragOffsetY += gridSwapYThresholdPx
                if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            dragOffsetY > gridSwapYThresholdPx && fromIdx + 2 <= currentList.lastIndex -> {
                moveLane(fromIdx, fromIdx + 2)
                dragOffsetY -= gridSwapYThresholdPx
                if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            dragOffsetX < -gridSwapXThresholdPx && fromIdx > 0 -> {
                moveLane(fromIdx, fromIdx - 1)
                dragOffsetX += gridSwapXThresholdPx
                if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            dragOffsetX > gridSwapXThresholdPx && fromIdx < currentList.lastIndex -> {
                moveLane(fromIdx, fromIdx + 1)
                dragOffsetX -= gridSwapXThresholdPx
                if (latestHapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    // Smooth edge auto-scroll while dragging a lane near top/bottom of viewport
    LaunchedEffect(draggingLaneId, useTwoColGrid) {
        val activeId = draggingLaneId ?: return@LaunchedEffect
        while (draggingLaneId == activeId) {
            val py = dragPointerY
            val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
            if (py >= 0f && viewportHeight > 0f) {
                if (py < edgeThresholdPx && listState.canScrollBackward) {
                    val factor = ((edgeThresholdPx - py) / edgeThresholdPx).coerceIn(0.15f, 1f)
                    val scrolled = listState.scrollBy(-maxScrollStepPx * factor)
                    if (scrolled != 0f) {
                        dragOffsetY += scrolled
                        if (useTwoColGrid) checkAndSwapGrid(activeId) else checkAndSwapSingleColumn(activeId)
                    }
                } else if (py > viewportHeight - edgeThresholdPx && listState.canScrollForward) {
                    val factor = ((py - (viewportHeight - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0.15f, 1f)
                    val scrolled = listState.scrollBy(maxScrollStepPx * factor)
                    if (scrolled != 0f) {
                        dragOffsetY += scrolled
                        if (useTwoColGrid) checkAndSwapGrid(activeId) else checkAndSwapSingleColumn(activeId)
                    }
                }
            }
            delay(16L)
        }
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(useTwoColGrid) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (latestLanes.size < 2) return@awaitEachGesture

                        val touchY = down.position.y.toInt() + listState.layoutInfo.viewportStartOffset
                        val hitLaneId: Int? = if (useTwoColGrid) {
                            val hitRow = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                (it.key as? String)?.startsWith("grid_row_") == true &&
                                    touchY in it.offset..(it.offset + it.size)
                            }
                            val rowIdx = (hitRow?.key as? String)?.removePrefix("grid_row_")?.toIntOrNull()
                            val colIdx = if (down.position.x < size.width / 2f) 0 else 1
                            rowIdx?.let { latestLanes.getOrNull(it * 2 + colIdx)?.id }
                        } else {
                            listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                it.key is Int && touchY in it.offset..(it.offset + it.size)
                            }?.key as? Int
                        }
                        if (hitLaneId == null) return@awaitEachGesture

                        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                        draggingLaneId = hitLaneId
                        dragOffsetY = 0f
                        dragOffsetX = 0f
                        dragPointerY = longPress.position.y
                        if (latestHapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        var pointerId = longPress.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                pointerId = change.id
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                dragPointerY = change.position.y
                                val delta = change.positionChange()
                                change.consume()
                                if (delta != Offset.Zero) {
                                    dragOffsetY += delta.y
                                    if (useTwoColGrid) {
                                        dragOffsetX += delta.x
                                        checkAndSwapGrid(hitLaneId)
                                    } else {
                                        checkAndSwapSingleColumn(hitLaneId)
                                    }
                                }
                            }
                        } finally {
                            draggingLaneId = null
                            dragOffsetY = 0f
                            dragOffsetX = 0f
                            dragPointerY = -1f
                        }
                    }
                },
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── Ultra-Compact Header Bar (NO giant card taking over screen!) ──
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cronómetro",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false,
                                color = SplashTheme.colors.textPrimary
                            )
                            Text(
                                text = "${if (isRaceMode) "Prova" else "Treino"} · ${sharedDistance}m ${strokeLabelPt(sharedStyle)} · ${poolMeters}m" +
                                    if (waveIntervalSec > 0) " · Onda ${waveIntervalSec}s" else "",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = SplashTheme.colors.brandPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { if (!anyLaneRunning) showOptionsSheet = true }
                            )
                        }
                        Row {
                            IconButton(onClick = { showOptionsSheet = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Tune, contentDescription = "Configurações", tint = SplashTheme.colors.brandPrimary)
                            }
                            IconButton(onClick = { AppPreferencesStore.update { it.copy(soundEnabled = !it.soundEnabled) } }, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    imageVector = if (prefs.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = "Som",
                                    tint = if (prefs.soundEnabled) SplashTheme.colors.brandPrimary else SplashTheme.colors.textMuted
                                )
                            }
                            if (lanes.size >= 2) {
                                IconButton(onClick = { AppPreferencesStore.update { it.copy(timerTwoColumnGrid = !it.timerTwoColumnGrid) } }, modifier = Modifier.size(38.dp)) {
                                    Icon(
                                        imageVector = if (useTwoColGrid) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                        contentDescription = "Grelha",
                                        tint = SplashTheme.colors.aquatic
                                    )
                                }
                            }
                            IconButton(onClick = onOpenPaceCalculator, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.Calculate, contentDescription = "Ritmo", tint = SplashTheme.colors.aquatic)
                            }
                            IconButton(onClick = { showLogSheet = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Default.History, contentDescription = "Registo", tint = SplashTheme.colors.textPrimary)
                            }
                        }
                    }

                    // Slim Team Strip (tapping a team opens Import Athletes popup ordered by last session!)
                    if (uiState.groups.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = workingGroupId == null,
                                    onClick = { workingGroupId = null },
                                    label = { Text("Todos", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                            items(uiState.groups, key = { it.id }) { g ->
                                FilterChip(
                                    selected = workingGroupId == g.id,
                                    onClick = {
                                        workingGroupId = g.id
                                        if (anyLaneRunning) {
                                            scope.launch {
                                                val res = snackbarHostState.showSnackbar(
                                                    message = "Equipa ${g.name} selecionada",
                                                    actionLabel = "Importar",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (res == SnackbarResult.ActionPerformed) teamToImport = g
                                            }
                                        } else {
                                            teamToImport = g
                                        }
                                    },
                                    label = { Text(g.name, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    // Slim 1-row Bulk Controls (NEVER wraps or clips!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                val now = SystemClock.elapsedRealtime()
                                buzzAndBeep(isLap = false)
                                var waveIdx = 0
                                updateLanes { list ->
                                    list.map { l ->
                                        if (l.phase == LanePhase.RUNNING) l
                                        else {
                                            val fresh = l.phase == LanePhase.RESTING || l.phase == LanePhase.IDLE || l.isCurrentTimeSaved
                                            val delayMs = waveIdx * waveIntervalSec * 1000L
                                            waveIdx++
                                            val startAt = now + delayMs
                                            l.copy(
                                                phase = LanePhase.RUNNING,
                                                baseElapsedMillis = if (fresh) 0L else l.baseElapsedMillis,
                                                startedAtRealtimeMs = startAt,
                                                waveStartAtRealtimeMs = if (delayMs > 0L) startAt else 0L,
                                                baseRestMillis = 0L,
                                                restStartedAtRealtimeMs = 0L,
                                                lastSavedElapsedMillis = if (fresh) 0L else l.lastSavedElapsedMillis,
                                                isCurrentTimeSaved = false,
                                                laps = if (fresh) emptyList() else l.laps
                                            )
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerRun),
                            modifier = Modifier.weight(1.1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(if (waveIntervalSec > 0) "Onda" else "Iniciar", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = {
                                val now = SystemClock.elapsedRealtime()
                                val candidates = lanes.mapNotNull { l ->
                                    val ms = l.currentElapsedMillis(now)
                                    if (ms > 0L && !l.isCurrentTimeSaved) Triple(l, ms, l.currentRestMillis(now)) else null
                                }
                                if (candidates.isEmpty()) return@Button

                                // Check if any lane has no athlete assigned
                                val unassigned = candidates.firstOrNull { !it.first.hasAssignedTarget() }
                                if (unassigned != null) {
                                    // Pause all running lanes first, then ask to associate
                                    updateLanes { list ->
                                        list.map { l ->
                                            if (l.phase == LanePhase.RUNNING) l.copy(phase = LanePhase.PAUSED, baseElapsedMillis = l.currentElapsedMillis(now), startedAtRealtimeMs = 0L, waveStartAtRealtimeMs = 0L)
                                            else l
                                        }
                                    }
                                    assignBeforeSaveLaneId = unassigned.first.id
                                    return@Button
                                }

                                buzzAndBeep(isLap = false)
                                // Keep saved times visible on every lane while entering REST!
                                updateLanes { list ->
                                    list.map { l ->
                                        val ms = l.currentElapsedMillis(now)
                                        if (ms > 0L) {
                                            l.copy(
                                                phase = LanePhase.RESTING,
                                                baseElapsedMillis = ms,
                                                startedAtRealtimeMs = 0L,
                                                waveStartAtRealtimeMs = 0L,
                                                baseRestMillis = 0L,
                                                restStartedAtRealtimeMs = now,
                                                lastSavedElapsedMillis = ms,
                                                isCurrentTimeSaved = true
                                            )
                                        } else l
                                    }
                                }
                                scope.launch {
                                    candidates.forEachIndexed { idx, (lane, ms, restMs) ->
                                        persistSingleLane(lane, ms, restMs, refreshAfter = idx == candidates.lastIndex)
                                    }
                                    snackbarHostState.showSnackbar("Guardadas ${candidates.size} pistas!", duration = SnackbarDuration.Short)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                            modifier = Modifier.weight(1.1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Guardar", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                val nextId = (lanes.maxOfOrNull { it.id } ?: 0) + 1
                                updateLanes { it + StopwatchLane(id = nextId, style = sharedStyle, distanceMeters = sharedDistance) }
                            },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Nova pista", modifier = Modifier.size(16.dp))
                            Text("${lanes.size}", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                val anyHasUnsaved = lanes.any { (it.phase != LanePhase.IDLE || it.baseElapsedMillis > 0L) && !it.isCurrentTimeSaved }
                                if (anyHasUnsaved && !anyLaneRunning) {
                                    showResetAllConfirm = true
                                } else if (anyLaneRunning) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Pausa os cronómetros antes de repor tudo.", duration = SnackbarDuration.Short)
                                    }
                                } else {
                                    updateLanes { list ->
                                        list.map { it.copy(phase = LanePhase.IDLE, baseElapsedMillis = 0L, lastSavedElapsedMillis = 0L, isCurrentTimeSaved = false, laps = emptyList()) }
                                    }
                                }
                            },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Repor tudo", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // ── Active Workout Runner Banner (compact!) ──────────────────────
            uiState.activeWorkoutRun?.let { run ->
                val block = run.currentBlock
                if (block != null) {
                    item(key = "workout_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(SplashTheme.colors.brandDeep, SplashTheme.colors.brandPrimary)))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("BLOCO ${run.currentBlockIndex + 1}/${run.plan.blocks.size} · ${block.zone.code}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.85f))
                                    Text("${block.reps}×${block.distanceMeters}m ${strokeLabelPt(block.style)} (${block.restSeconds}s)", fontWeight = FontWeight.Black, fontSize = 13.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(enabled = run.hasPrevious, onClick = { viewModel.advanceWorkoutBlock(-1) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.ChevronLeft, contentDescription = "Anterior", tint = Color.White)
                                    }
                                    IconButton(enabled = run.hasNext, onClick = { viewModel.advanceWorkoutBlock(+1) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.ChevronRight, contentDescription = "Próximo", tint = Color.White)
                                    }
                                    IconButton(onClick = { viewModel.clearActiveWorkout() }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Stopwatch Lanes (1-col or 2-col grid, long-press to drag & reorder) ──
            if (useTwoColGrid) {
                val rows = lanes.chunked(2).withIndex().toList()
                items(rows, key = { "grid_row_${it.index}" }) { (_, pair) ->
                    val rowHasDragged = pair.any { it.id == draggingLaneId }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (rowHasDragged) 10f else 0f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { lane ->
                            val isDragging = lane.id == draggingLaneId
                            val singleAthlete = if (lane.targetType == LaneTargetType.ATHLETES && lane.athleteIds.size == 1) athletesById[lane.athleteIds.first()] else null
                            val pbMillis = remember(singleAthlete, lane.style, lane.distanceMeters) { singleAthlete?.personalBestMillis(lane.style, lane.distanceMeters) }
                            val hasDuplicate = lane.targetType == LaneTargetType.ATHLETES && lane.athleteIds.any { it in duplicateAthleteIds }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .zIndex(if (isDragging) 12f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        translationX = if (isDragging) dragOffsetX else 0f
                                        scaleX = if (isDragging) 1.03f else 1f
                                        scaleY = if (isDragging) 1.03f else 1f
                                        shadowElevation = if (isDragging) 18f else 0f
                                        shape = RoundedCornerShape(18.dp)
                                        clip = false
                                    }
                            ) {
                                StopwatchLaneCardV2(
                                    lane = lane,
                                    laneNumber = lanes.indexOfFirst { it.id == lane.id } + 1,
                                    targetLabel = targetLabelFor(lane),
                                    pbMillis = pbMillis,
                                    hasDuplicateAthlete = hasDuplicate,
                                    compactMode = true,
                                    poolMeters = poolMeters,
                                    restTargetSec = restTargetSec,
                                    tapCardForLap = prefs.tapCardForLap,
                                    canRemove = lanes.size > 1,
                                    canReorder = lanes.size > 1,
                                    isDragging = isDragging,
                                    nowProvider = { nowRealtimeState.longValue },
                                    onPickTarget = { pickerLaneId = lane.id },
                                    onPickDistance = { customDistanceLaneId = lane.id },
                                    onOpenPb = { if (singleAthlete != null) onOpenAthleteRecord(singleAthlete.id, lane.style, lane.distanceMeters) },
                                    onStart = { startLane(lane.id) },
                                    onPause = { pauseLane(lane.id) },
                                    onLap = { recordLap(lane.id) },
                                    onRest = { startRest(lane.id) },
                                    onSave = { performSaveLane(lane) },
                                    onReset = { resetLane(lane.id) },
                                    onRemove = {
                                        if ((lane.phase != LanePhase.IDLE || lane.baseElapsedMillis > 0L) && !lane.isCurrentTimeSaved && !anyLaneRunning) {
                                            removeLaneConfirm = lane
                                        } else if (lane.phase != LanePhase.RUNNING) {
                                            updateLanes { list -> list.filterNot { it.id == lane.id } }
                                        }
                                    }
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(lanes, key = { it.id }) { lane ->
                    val isDragging = lane.id == draggingLaneId
                    val singleAthlete = if (lane.targetType == LaneTargetType.ATHLETES && lane.athleteIds.size == 1) athletesById[lane.athleteIds.first()] else null
                    val pbMillis = remember(singleAthlete, lane.style, lane.distanceMeters) { singleAthlete?.personalBestMillis(lane.style, lane.distanceMeters) }
                    val hasDuplicate = lane.targetType == LaneTargetType.ATHLETES && lane.athleteIds.any { it in duplicateAthleteIds }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!isDragging) Modifier.animateItem() else Modifier)
                            .zIndex(if (isDragging) 10f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                                shadowElevation = if (isDragging) 18f else 0f
                                shape = RoundedCornerShape(18.dp)
                                clip = false
                            }
                    ) {
                        StopwatchLaneCardV2(
                            lane = lane,
                            laneNumber = lanes.indexOfFirst { it.id == lane.id } + 1,
                            targetLabel = targetLabelFor(lane),
                            pbMillis = pbMillis,
                            hasDuplicateAthlete = hasDuplicate,
                            compactMode = false,
                            poolMeters = poolMeters,
                            restTargetSec = restTargetSec,
                            tapCardForLap = prefs.tapCardForLap,
                            canRemove = lanes.size > 1,
                            canReorder = lanes.size > 1,
                            isDragging = isDragging,
                            nowProvider = { nowRealtimeState.longValue },
                            onPickTarget = { pickerLaneId = lane.id },
                            onPickDistance = { customDistanceLaneId = lane.id },
                            onOpenPb = { if (singleAthlete != null) onOpenAthleteRecord(singleAthlete.id, lane.style, lane.distanceMeters) },
                            onStart = { startLane(lane.id) },
                            onPause = { pauseLane(lane.id) },
                            onLap = { recordLap(lane.id) },
                            onRest = { startRest(lane.id) },
                            onSave = { performSaveLane(lane) },
                            onReset = { resetLane(lane.id) },
                            onRemove = {
                                if ((lane.phase != LanePhase.IDLE || lane.baseElapsedMillis > 0L) && !lane.isCurrentTimeSaved && !anyLaneRunning) {
                                    removeLaneConfirm = lane
                                } else if (lane.phase != LanePhase.RUNNING) {
                                    updateLanes { list -> list.filterNot { it.id == lane.id } }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // ── Timer Options Sheet (clean replacement for the bulky card!) ──────────
    if (showOptionsSheet) {
        SplashModalSheet(onDismiss = { showOptionsSheet = false }) {
            Text("Opções do Cronómetro", style = MaterialTheme.typography.titleLarge)

            Text("MODO & PISCINA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = !isRaceMode, onClick = { isRaceMode = false }, label = { Text("Treino") }) }
                item { FilterChip(selected = isRaceMode, onClick = { isRaceMode = true }, label = { Text("Prova") }) }
                item { FilterChip(selected = poolMeters == 25, onClick = { poolMeters = 25 }, label = { Text("25m") }) }
                item { FilterChip(selected = poolMeters == 50, onClick = { poolMeters = 50 }, label = { Text("50m") }) }
            }

            Text("PARTIDA EM ONDA & DESCANSO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(0 to "Partida junta", 5 to "Onda 5s", 10 to "Onda 10s")) { (sec, label) ->
                    FilterChip(selected = waveIntervalSec == sec, onClick = { waveIntervalSec = sec }, label = { Text(label) })
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(0 to "Livre", 15 to "15s", 30 to "30s", 45 to "45s", 60 to "60s")) { (sec, label) ->
                    FilterChip(selected = restTargetSec == sec, onClick = { restTargetSec = sec }, label = { Text("Desc. $label") })
                }
            }

            Text("ESTILO & DISTÂNCIA PADRÃO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TIMER_STYLES) { st ->
                    FilterChip(
                        selected = sharedStyle == st,
                        onClick = {
                            sharedStyle = st
                            updateLanes { list -> list.map { if (it.phase == LanePhase.IDLE) it.copy(style = st) else it } }
                        },
                        label = { Text(strokeLabelPt(st)) }
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(TIMER_DISTANCES) { d ->
                    FilterChip(
                        selected = sharedDistance == d,
                        onClick = {
                            sharedDistance = d
                            updateLanes { list -> list.map { if (it.phase == LanePhase.IDLE) it.copy(distanceMeters = d) else it } }
                        },
                        label = { Text("${d}m") }
                    )
                }
            }

            HorizontalDivider(color = SplashTheme.colors.border)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showOptionsSheet = false; showNotesDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Notas", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { showOptionsSheet = false; onOpenWorkouts() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Planos", fontSize = 12.sp)
                }
            }
        }
    }

    // ── Scheduled Group Confirmation Popup (ONLY when NO timer is counting!) ─
    if (!anyLaneRunning) {
        scheduledPromptMatch?.let { match ->
            AlertDialog(
                onDismissRequest = { scheduledPromptMatch = null },
                containerColor = SplashTheme.colors.surface,
                title = { Text("Treino agendado: ${match.group.name}", fontWeight = FontWeight.Black) },
                text = {
                    Text("Estás no horário de ${match.group.name} (${match.slot.time}). Queres importar os atletas desta equipa para os cronómetros?")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val grp = match.group
                            scheduledPromptMatch = null
                            teamToImport = grp
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                    ) { Text("Escolher atletas") }
                },
                dismissButton = {
                    TextButton(onClick = { scheduledPromptMatch = null }) { Text("Agora não") }
                }
            )
        }
    }

    // ── Team Athletes Import Popup (Pre-selected & ordered by last session!) ─
    teamToImport?.let { group ->
        val members = remember(group, uiState.athletes) {
            val idSet = group.athleteIds.toSet()
            uiState.athletes.filter { it.id in idSet }
        }
        val initialOrdered = remember(group.id, members) {
            orderAthletesForTeamImport(members, TeamLaneMemoryStore.getLastOrder(context, group.id))
        }
        TeamImportAthletesSheetV2(
            group = group,
            initialOrdered = initialOrdered,
            onImport = { orderedSelectedIds ->
                if (orderedSelectedIds.isNotEmpty()) {
                    TeamLaneMemoryStore.saveOrder(context, group.id, orderedSelectedIds)
                    workingGroupId = group.id
                    val newLanes = orderedSelectedIds.mapIndexed { idx, aId ->
                        StopwatchLane(
                            id = idx + 1,
                            style = sharedStyle,
                            distanceMeters = sharedDistance,
                            targetType = LaneTargetType.ATHLETES,
                            athleteIds = listOf(aId),
                            targetGroupId = group.id
                        )
                    }
                    updateLanes { newLanes }
                    scope.launch {
                        snackbarHostState.showSnackbar("Importados ${orderedSelectedIds.size} atletas de ${group.name}!", duration = SnackbarDuration.Short)
                    }
                }
                teamToImport = null
            },
            onDismiss = { teamToImport = null }
        )
    }

    // ── Associate Athlete Before Save Sheet (when saving unassigned lane!) ───
    assignBeforeSaveLaneId?.let { laneId ->
        val lane = lanes.firstOrNull { it.id == laneId }
        if (lane != null) {
            LaneTargetPickerSheetV2(
                title = "Associar atleta para guardar",
                confirmLabel = "Associar e Guardar",
                lane = lane,
                athletes = scopedAthletes.ifEmpty { uiState.athletes },
                groups = uiState.groups,
                onApply = { targetType, athleteIds, groupId, subGroupId ->
                    val updatedLane = lane.copy(
                        targetType = targetType,
                        athleteIds = athleteIds,
                        targetGroupId = groupId,
                        targetSubGroupId = subGroupId
                    )
                    updateLanes { list -> list.map { if (it.id == laneId) updatedLane else it } }
                    assignBeforeSaveLaneId = null
                    if (updatedLane.hasAssignedTarget()) {
                        performSaveLane(updatedLane)
                    }
                },
                onDismiss = { assignBeforeSaveLaneId = null }
            )
        }
    }

    // ── Regular Lane Target Picker Sheet ─────────────────────────────────────
    pickerLaneId?.let { laneId ->
        val lane = lanes.firstOrNull { it.id == laneId }
        if (lane != null) {
            LaneTargetPickerSheetV2(
                title = "Atribuir pista",
                confirmLabel = "Confirmar pista",
                lane = lane,
                athletes = scopedAthletes.ifEmpty { uiState.athletes },
                groups = uiState.groups,
                onApply = { targetType, athleteIds, groupId, subGroupId ->
                    updateLanes { list ->
                        list.map {
                            if (it.id != laneId) it
                            else it.copy(targetType = targetType, athleteIds = athleteIds, targetGroupId = groupId, targetSubGroupId = subGroupId)
                        }
                    }
                    pickerLaneId = null
                },
                onDismiss = { pickerLaneId = null }
            )
        }
    }

    // ── Per-lane Style & Distance Picker (with SplashModalSheet + numeric!) ──
    customDistanceLaneId?.let { laneId ->
        val lane = lanes.firstOrNull { it.id == laneId }
        if (lane != null) {
            var styleSel by remember(lane) { mutableStateOf(lane.style) }
            var distText by remember(lane) { mutableStateOf("${lane.distanceMeters}m") }
            SplashModalSheet(onDismiss = { customDistanceLaneId = null }) {
                Text("Estilo e distância da pista", style = MaterialTheme.typography.titleLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TIMER_STYLES) { st -> FilterChip(selected = styleSel == st, onClick = { styleSel = st }, label = { Text(strokeLabelPt(st)) }) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TIMER_DISTANCES) { d -> FilterChip(selected = distText == "${d}m", onClick = { distText = "${d}m" }, label = { Text("${d}m") }) }
                }
                SplashDistanceField(value = distText, onValueChange = { distText = it }, label = "Distância personalizada")
                SplashPrimaryButton(
                    text = "Aplicar",
                    onClick = {
                        val meters = distText.filter(Char::isDigit).toIntOrNull()?.coerceAtLeast(10) ?: lane.distanceMeters
                        updateLanes { list -> list.map { if (it.id == laneId) it.copy(style = styleSel, distanceMeters = meters) else it } }
                        customDistanceLaneId = null
                    }
                )
            }
        }
    }

    if (showNotesDialog) {
        SplashModalSheet(onDismiss = { showNotesDialog = false }) {
            Text("Notas da sessão", style = MaterialTheme.typography.titleLarge)
            SplashTextField(value = sessionTitle, onValueChange = { sessionTitle = it }, label = "Título (ex: Série principal 4×100m)")
            SplashTextField(value = sessionComment, onValueChange = { sessionComment = it }, label = "Comentário", singleLine = false)
            SplashPrimaryButton(text = "Guardar notas", onClick = { showNotesDialog = false })
        }
    }

    if (showResetAllConfirm && !anyLaneRunning) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Repor todas as pistas?", fontWeight = FontWeight.Black) },
            text = { Text("Os tempos ainda não guardados serão perdidos.") },
            confirmButton = {
                Button(
                    onClick = {
                        if (prefs.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        updateLanes { list ->
                            list.map {
                                it.copy(
                                    phase = LanePhase.IDLE,
                                    baseElapsedMillis = 0L,
                                    startedAtRealtimeMs = 0L,
                                    baseRestMillis = 0L,
                                    restStartedAtRealtimeMs = 0L,
                                    waveStartAtRealtimeMs = 0L,
                                    lastSavedElapsedMillis = 0L,
                                    isCurrentTimeSaved = false,
                                    laps = emptyList()
                                )
                            }
                        }
                        showResetAllConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                ) { Text("Repor tudo") }
            },
            dismissButton = { TextButton(onClick = { showResetAllConfirm = false }) { Text("Cancelar") } }
        )
    }

    removeLaneConfirm?.let { target ->
        if (!anyLaneRunning) {
            AlertDialog(
                onDismissRequest = { removeLaneConfirm = null },
                containerColor = SplashTheme.colors.surface,
                title = { Text("Fechar pista com tempo por guardar?", fontWeight = FontWeight.Black) },
                text = { Text("Esta pista tem um tempo registado ainda não guardado.") },
                confirmButton = {
                    Button(
                        onClick = { updateLanes { list -> list.filterNot { it.id == target.id } }; removeLaneConfirm = null },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                    ) { Text("Fechar pista") }
                },
                dismissButton = { TextButton(onClick = { removeLaneConfirm = null }) { Text("Cancelar") } }
            )
        }
    }

    if (showLogSheet) {
        SplashModalSheet(onDismiss = { showLogSheet = false }, scrollable = false) {
            Text("Registo de Cronometragens", style = MaterialTheme.typography.titleLarge)
            if (uiState.sessions.isEmpty()) {
                Text("Ainda não existem cronometragens guardadas.", color = SplashTheme.colors.textMuted)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.sessions, key = { it.id.ifBlank { "${it.date}_${it.time}_${it.targetLabel}" } }) { s ->
                        SplashCard(containerColor = SplashTheme.colors.surfaceVariant, contentPadding = PaddingValues(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${s.date} · ${s.distance} ${strokeLabelPt(s.style)}", fontWeight = FontWeight.Bold)
                                    Text(s.targetLabel, fontSize = 12.sp, color = SplashTheme.colors.textSecondary)
                                    if (s.title.isNotBlank()) Text(s.title, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                    if (s.laps.isNotEmpty()) Text("Parciais: ${s.laps.joinToString(" | ")}", fontSize = 10.sp, color = SplashTheme.colors.aquatic)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TabularTimeText(s.time, fontSize = 15.sp, color = SplashTheme.colors.brandPrimary)
                                    IconButton(onClick = { deleteSessionCandidate = s }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar", tint = SplashTheme.colors.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleteSessionCandidate?.let { session ->
        AlertDialog(
            onDismissRequest = { deleteSessionCandidate = null },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Apagar cronometragem?", fontWeight = FontWeight.Black) },
            text = { Text("Queres apagar apenas do log ou também do histórico individual dos atletas?") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        scope.launch { viewModel.deleteTimerTrainingSession(session, removeFromAthletes = false); deleteSessionCandidate = null }
                    }) { Text("Só do log") }
                    Button(
                        onClick = {
                            scope.launch { viewModel.deleteTimerTrainingSession(session, removeFromAthletes = true); deleteSessionCandidate = null }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                    ) { Text("Apagar tudo") }
                }
            },
            dismissButton = { TextButton(onClick = { deleteSessionCandidate = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun TeamImportAthletesSheetV2(
    group: AuthRepository.TrainingGroup,
    initialOrdered: OrderedTeamImport,
    onImport: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var orderedList by remember(initialOrdered) { mutableStateOf(initialOrdered.orderedAthletes) }
    var selectedSet by remember(initialOrdered) { mutableStateOf(initialOrdered.preselectedIds.toSet()) }

    SplashModalSheet(onDismiss = onDismiss, scrollable = false) {
        Text("Importar · ${group.name}", style = MaterialTheme.typography.titleLarge)
        Text(
            "Pré-selecionados pela ordem da última sessão. Podes ativar/desativar ou ajustar a ordem das pistas.",
            style = MaterialTheme.typography.bodyMedium,
            color = SplashTheme.colors.textSecondary
        )

        if (orderedList.isEmpty()) {
            Text("Este grupo ainda não tem atletas associados.", color = SplashTheme.colors.textMuted)
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(orderedList.indices.toList()) { idx ->
                    val athlete = orderedList[idx]
                    val checked = athlete.id in selectedSet
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (checked) SplashTheme.colors.brandPrimary.copy(alpha = 0.12f) else SplashTheme.colors.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedSet = if (checked) selectedSet - athlete.id else selectedSet + athlete.id
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedSet = if (it) selectedSet + athlete.id else selectedSet - athlete.id
                                }
                            )
                            Text(
                                text = "${idx + 1}. ${athlete.name}",
                                fontWeight = FontWeight.SemiBold,
                                color = SplashTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    val mutable = orderedList.toMutableList()
                                    val tmp = mutable[idx - 1]
                                    mutable[idx - 1] = mutable[idx]
                                    mutable[idx] = tmp
                                    orderedList = mutable
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Subir", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                enabled = idx < orderedList.lastIndex,
                                onClick = {
                                    val mutable = orderedList.toMutableList()
                                    val tmp = mutable[idx + 1]
                                    mutable[idx + 1] = mutable[idx]
                                    mutable[idx] = tmp
                                    orderedList = mutable
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Descer", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        val orderedSelectedIds = orderedList.filter { it.id in selectedSet }.map { it.id }
        SplashPrimaryButton(
            text = "Importar ${orderedSelectedIds.size} pistas",
            enabled = orderedSelectedIds.isNotEmpty(),
            onClick = { onImport(orderedSelectedIds) }
        )
    }
}

@Composable
private fun StopwatchLaneCardV2(
    lane: StopwatchLane,
    laneNumber: Int,
    targetLabel: String,
    pbMillis: Long?,
    hasDuplicateAthlete: Boolean,
    compactMode: Boolean,
    poolMeters: Int,
    restTargetSec: Int,
    tapCardForLap: Boolean,
    canRemove: Boolean,
    canReorder: Boolean,
    isDragging: Boolean,
    nowProvider: () -> Long,
    onPickTarget: () -> Unit,
    onPickDistance: () -> Unit,
    onOpenPb: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onRest: () -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    onRemove: () -> Unit
) {
    val stateColor = when (lane.phase) {
        LanePhase.RUNNING -> SplashTheme.colors.timerRun
        LanePhase.RESTING -> SplashTheme.colors.timerRest
        LanePhase.PAUSED -> SplashTheme.colors.timerPause
        LanePhase.IDLE -> SplashTheme.colors.timerIdle
    }
    val stateLabel = when (lane.phase) {
        LanePhase.RUNNING -> "CORRER"
        LanePhase.RESTING -> "DESCANSO"
        LanePhase.PAUSED -> "PAUSA"
        LanePhase.IDLE -> "PRONTO"
    }
    val splitAnalysis = remember(lane.laps, lane.phase) {
        if (lane.phase != LanePhase.RUNNING && lane.laps.size >= 2) {
            analyzeSplitStrategy(lane.laps.map { it.splitMillis })
        } else null
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDragging) SplashTheme.colors.surfaceVariant else SplashTheme.colors.surface,
        border = BorderStroke(
            width = when {
                isDragging -> 2.5.dp
                lane.phase == LanePhase.RUNNING -> 2.dp
                else -> 1.dp
            },
            color = when {
                isDragging -> SplashTheme.colors.brandPrimary
                hasDuplicateAthlete -> SplashTheme.colors.warning
                lane.phase == LanePhase.IDLE -> SplashTheme.colors.border
                else -> stateColor
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(if (compactMode) 10.dp else 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canReorder) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = "Agarrar para reordenar",
                        tint = if (isDragging) SplashTheme.colors.brandPrimary else SplashTheme.colors.textMuted.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = stateColor.copy(alpha = 0.16f)) {
                    Text(
                        if (compactMode) "P$laneNumber" else "P$laneNumber · $stateLabel",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false,
                        color = stateColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SplashTheme.colors.surfaceVariant,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onPickTarget)
                ) {
                    Text(
                        text = targetLabel,
                        fontSize = if (compactMode) 11.sp else 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (lane.hasAssignedTarget()) SplashTheme.colors.textPrimary else SplashTheme.colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                if (!compactMode) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = strokeColor(lane.style).copy(alpha = 0.14f),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPickDistance)
                    ) {
                        Text(
                            text = "${lane.distanceMeters}m ${strokeLabelPt(lane.style)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = strokeColor(lane.style),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Remover pista", tint = SplashTheme.colors.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (hasDuplicateAthlete) {
                Text("⚠ Atleta repetido noutra pista", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SplashTheme.colors.warning)
            }

            if (pbMillis != null && !compactMode) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SplashTheme.colors.pbGold.copy(alpha = 0.12f))
                        .clickable(onClick = onOpenPb)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SplashTheme.colors.pbGold, modifier = Modifier.size(14.dp))
                    Text("PB: ${formatMillisToSwimTime(pbMillis)}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = SplashTheme.colors.pbGold)
                    formatPacePer100m(pbMillis, lane.distanceMeters)?.let {
                        Text("($it)", fontSize = 10.sp, color = SplashTheme.colors.textSecondary)
                    }
                }
            }

            // Isolated Leaf Live Clock Display (keeps saved time visible during REST until next start!)
            LiveLaneClockDisplay(
                lane = lane,
                stateColor = stateColor,
                restTargetSec = restTargetSec,
                compactMode = compactMode,
                tapForLapEnabled = tapCardForLap && lane.phase == LanePhase.RUNNING,
                nowProvider = nowProvider,
                onTapClock = onLap
            )

            if (splitAnalysis != null && !compactMode) {
                val badgeColor = when (splitAnalysis.strategy) {
                    SplitStrategy.NEGATIVE -> SplashTheme.colors.success
                    SplitStrategy.EVEN -> SplashTheme.colors.brandPrimary
                    SplitStrategy.POSITIVE -> SplashTheme.colors.warning
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeColor.copy(alpha = 0.11f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(splitAnalysis.strategy.labelPt, fontSize = 10.sp, fontWeight = FontWeight.Black, color = badgeColor)
                    Text(
                        "1ª: ${formatMillisToSwimTime(splitAnalysis.firstHalfMillis)} · 2ª: ${formatMillisToSwimTime(splitAnalysis.secondHalfMillis)} (${formatMillisCompactDelta(splitAnalysis.deltaMillis)})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = SplashTheme.colors.textPrimary
                    )
                }
            }

            if (lane.laps.isNotEmpty() && !compactMode) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(lane.laps.indices.toList()) { idx ->
                        val lap = lane.laps[idx]
                        val distLabel = "${(idx + 1) * poolMeters}m"
                        val prevSplit = lane.laps.getOrNull(idx - 1)?.splitMillis
                        val deltaColor = when {
                            prevSplit == null -> SplashTheme.colors.textSecondary
                            lap.splitMillis <= prevSplit -> SplashTheme.colors.success
                            else -> SplashTheme.colors.error
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = SplashTheme.colors.surfaceVariant) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(distLabel, fontSize = 10.sp, fontWeight = FontWeight.Black, color = SplashTheme.colors.aquatic)
                                TabularTimeText(formatMillisToSwimTime(lap.cumulativeMillis), fontSize = 13.sp)
                                TabularTimeText("+${formatMillisToSwimTime(lap.splitMillis)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = deltaColor)
                            }
                        }
                    }
                }
            }

            // Ergonomic Poolside Controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (lane.phase) {
                    LanePhase.IDLE -> {
                        Button(
                            onClick = onStart,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerRun),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("INICIAR", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                    }
                    LanePhase.RUNNING -> {
                        Button(
                            onClick = onLap,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.aquatic),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) { Text(if (compactMode) "LAP" else "PARCIAL", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        Button(
                            onClick = onPause,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerPause),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) { Text(if (compactMode) "PARAR" else "PAUSAR", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        if (!compactMode) {
                            FilledTonalIconButton(onClick = onRest, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.HourglassBottom, contentDescription = "Descanso")
                            }
                        }
                    }
                    LanePhase.PAUSED -> {
                        Button(
                            onClick = onSave,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) { Text("GUARDAR", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        if (!compactMode) {
                            OutlinedButton(
                                onClick = onStart,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(if (lane.isCurrentTimeSaved) "Novo" else "Retomar", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        }
                        IconButton(onClick = onReset, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Repor", tint = SplashTheme.colors.textMuted)
                        }
                    }
                    LanePhase.RESTING -> {
                        Button(
                            onClick = onStart,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerRun),
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) { Text(if (compactMode) "NOVO" else "PRÓXIMA (00.00)", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        if (lane.baseElapsedMillis > 0L && !lane.isCurrentTimeSaved && !compactMode) {
                            OutlinedButton(
                                onClick = onSave,
                                modifier = Modifier.weight(0.9f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Guardar", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        }
                        IconButton(onClick = onReset, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Repor", tint = SplashTheme.colors.textMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveLaneClockDisplay(
    lane: StopwatchLane,
    stateColor: Color,
    restTargetSec: Int,
    compactMode: Boolean,
    tapForLapEnabled: Boolean,
    nowProvider: () -> Long,
    onTapClock: () -> Unit
) {
    val now = nowProvider()
    val waitingWave = lane.isWaitingForWave(now)
    val elapsedMs = lane.currentElapsedMillis(now)
    val restMs = lane.currentRestMillis(now)
    val paceLabel = if (elapsedMs > 500L && lane.phase != LanePhase.IDLE) formatPacePer100m(elapsedMs, lane.distanceMeters) else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(stateColor.copy(alpha = if (lane.phase == LanePhase.IDLE) 0.06f else 0.11f))
            .then(if (tapForLapEnabled) Modifier.clickable(onClick = onTapClock) else Modifier)
            .padding(vertical = if (compactMode) 10.dp else 13.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (waitingWave) {
                Text(
                    text = "ONDA ${lane.waveCountdownSec(now)}s",
                    fontSize = if (compactMode) 20.sp else 26.sp,
                    fontWeight = FontWeight.Black,
                    color = SplashTheme.colors.warning
                )
            } else if (lane.phase == LanePhase.RESTING) {
                val targetMs = restTargetSec * 1000L
                val isOverRest = targetMs > 0L && restMs >= targetMs
                // Keep saved swim time clearly visible until the next start!
                val displaySaved = if (lane.lastSavedElapsedMillis > 0L) lane.lastSavedElapsedMillis else lane.baseElapsedMillis
                if (displaySaved > 0L) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (lane.isCurrentTimeSaved) "✓ GUARDADO" else "ÚLTIMO",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (lane.isCurrentTimeSaved) SplashTheme.colors.success else SplashTheme.colors.textSecondary
                        )
                        TabularTimeText(
                            text = formatMillisToSwimTime(displaySaved),
                            fontSize = if (compactMode) 16.sp else 22.sp,
                            color = SplashTheme.colors.textPrimary
                        )
                    }
                }
                Text(
                    text = if (isOverRest) "PARTIR AGORA!" else "DESCANSO",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isOverRest) SplashTheme.colors.success else SplashTheme.colors.timerRest
                )
                Text(
                    text = formatMillisToSwimTime(restMs),
                    style = TextStyle(
                        fontSize = if (compactMode) 22.sp else 32.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isOverRest) SplashTheme.colors.success else SplashTheme.colors.timerRest,
                        fontFeatureSettings = "tnum"
                    )
                )
            } else {
                Text(
                    text = formatMillisToSwimTime(elapsedMs),
                    style = TextStyle(
                        fontSize = if (compactMode) 26.sp else 40.sp,
                        fontWeight = FontWeight.Black,
                        color = SplashTheme.colors.textPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (!compactMode && paceLabel != null) {
                    Text(
                        text = if (tapForLapEnabled) "$paceLabel · Toca aqui para Parcial" else paceLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SplashTheme.colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun LaneTargetPickerSheetV2(
    title: String,
    confirmLabel: String,
    lane: StopwatchLane,
    athletes: List<AuthRepository.AthleteProfile>,
    groups: List<AuthRepository.TrainingGroup>,
    onApply: (LaneTargetType, List<String>, String?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf(lane.targetType) }
    var selectedAthleteIds by remember { mutableStateOf(lane.athleteIds.toSet()) }
    var selectedGroupId by remember { mutableStateOf(lane.targetGroupId) }
    var selectedSubGroupId by remember { mutableStateOf(lane.targetSubGroupId) }
    var query by remember { mutableStateOf("") }

    SplashModalSheet(onDismiss = onDismiss, scrollable = false) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == LaneTargetType.ATHLETES, onClick = { mode = LaneTargetType.ATHLETES }, label = { Text("Atletas") })
            FilterChip(selected = mode == LaneTargetType.GROUP, onClick = { mode = LaneTargetType.GROUP }, label = { Text("Grupo") })
        }

        if (mode == LaneTargetType.ATHLETES) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Pesquisar atleta…") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            val q = normalizeSearchText(query)
            val list = athletes.filter { q.isEmpty() || normalizeSearchText(it.name).contains(q) }
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list, key = { it.id }) { a ->
                    val checked = a.id in selectedAthleteIds
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (checked) SplashTheme.colors.brandPrimary.copy(alpha = 0.12f) else SplashTheme.colors.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            selectedAthleteIds = if (checked) selectedAthleteIds - a.id else selectedAthleteIds + a.id
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(a.name, fontWeight = FontWeight.SemiBold, color = SplashTheme.colors.textPrimary)
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedAthleteIds = if (it) selectedAthleteIds + a.id else selectedAthleteIds - a.id
                            })
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(groups, key = { it.id }) { g ->
                    val isGroupSel = selectedGroupId == g.id && selectedSubGroupId == null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isGroupSel) SplashTheme.colors.brandPrimary.copy(alpha = 0.12f) else SplashTheme.colors.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            selectedGroupId = g.id; selectedSubGroupId = null
                        }
                    ) {
                        Text("${g.name} (${g.athleteIds.size} atletas)", fontWeight = FontWeight.Bold, modifier = Modifier.padding(14.dp))
                    }
                    g.subGroups.forEach { sg ->
                        val isSubSel = selectedGroupId == g.id && selectedSubGroupId == sg.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSubSel) SplashTheme.colors.aquatic.copy(alpha = 0.16f) else SplashTheme.colors.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 4.dp).clip(RoundedCornerShape(10.dp)).clickable {
                                selectedGroupId = g.id; selectedSubGroupId = sg.id
                            }
                        ) {
                            Text("↳ ${sg.name} (${sg.skillLevel})", fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }
        }

        val canConfirm = (mode == LaneTargetType.ATHLETES && selectedAthleteIds.isNotEmpty()) ||
            (mode != LaneTargetType.ATHLETES && !selectedGroupId.isNullOrBlank())

        SplashPrimaryButton(
            text = confirmLabel,
            enabled = canConfirm,
            onClick = {
                val finalType = if (mode == LaneTargetType.GROUP && selectedSubGroupId != null) LaneTargetType.SUBGROUP else mode
                onApply(finalType, selectedAthleteIds.toList(), selectedGroupId, selectedSubGroupId)
            }
        )
    }
}
