package com.splashcontroll.v2.ui.screens

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.SplashCard
import com.splashcontroll.v2.ui.components.SplashPrimaryButton
import com.splashcontroll.v2.ui.components.SplashTextField
import com.splashcontroll.v2.ui.components.TabularTimeText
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
    onOpenPaceCalculator: () -> Unit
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
    var waveIntervalSec by remember { mutableIntStateOf(0) } // 0 = simultaneous, 5 = 5s wave, 10 = 10s wave
    var restTargetSec by remember { mutableIntStateOf(0) } // 0 = off, 15/30/45/60s rest countdown
    var sharedStyle by remember { mutableStateOf("Freestyle") }
    var sharedDistance by remember { mutableIntStateOf(100) }
    var sessionTitle by remember { mutableStateOf("") }
    var sessionComment by remember { mutableStateOf("") }

    var showLogSheet by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showResetAllConfirm by remember { mutableStateOf(false) }
    var removeLaneConfirm by remember { mutableStateOf<StopwatchLane?>(null) }
    var pickerLaneId by remember { mutableStateOf<Int?>(null) }
    var customDistanceLaneId by remember { mutableStateOf<Int?>(null) }
    var deleteSessionCandidate by remember { mutableStateOf<AuthRepository.TimerTrainingSession?>(null) }

    // Apply preselected group when jumping from Dashboard/Calendar/Groups
    LaunchedEffect(preselectedGroupId) {
        if (!preselectedGroupId.isNullOrBlank()) {
            workingGroupId = preselectedGroupId
            onConsumePreselectedGroup()
        }
    }

    // Keep screen awake while any lane is running or resting!
    val hasActiveLane = lanes.any { it.phase == LanePhase.RUNNING || it.phase == LanePhase.RESTING }
    DisposableEffect(hasActiveLane, prefs.keepScreenOnTimer) {
        val window = (context as? Activity)?.window
        if (hasActiveLane && prefs.keepScreenOnTimer) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Isolated 50ms clock tick — read ONLY inside leaf time text composables!
    val nowRealtimeState = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(hasActiveLane) {
        if (hasActiveLane) {
            while (true) {
                nowRealtimeState.longValue = SystemClock.elapsedRealtime()
                delay(50L)
            }
        } else {
            nowRealtimeState.longValue = SystemClock.elapsedRealtime()
        }
    }

    fun buzz() {
        if (prefs.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun updateLanes(transform: (List<StopwatchLane>) -> List<StopwatchLane>) {
        val next = transform(lanes)
        lanes = next
        TimerV2Persistence.saveAsync(context, userId, next)
    }

    val athletesById = remember(uiState.athletes) { uiState.athletes.associateBy { it.id } }
    val groupsById = remember(uiState.groups) { uiState.groups.associateBy { it.id } }

    val scopedAthletes = remember(uiState.athletes, workingGroupId, groupsById) {
        val g = workingGroupId?.let { groupsById[it] }
        if (g != null) {
            val idSet = g.athleteIds.toSet()
            uiState.athletes.filter { it.id in idSet }
        } else uiState.athletes
    }

    fun targetLabelFor(lane: StopwatchLane): String = when (lane.targetType) {
        LaneTargetType.ATHLETES -> {
            if (lane.athleteIds.isEmpty()) "Sem atleta"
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
            "Novo PB para $names em $distText ${strokeLabelPt(lane.style)} ($formattedTime)!"
        } else {
            "Guardado: $distText ${strokeLabelPt(lane.style)} · $formattedTime"
        }
    }

    fun startLane(laneId: Int, delayMs: Long = 0L) {
        val now = SystemClock.elapsedRealtime()
        buzz()
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId) l
                else {
                    val updatedLaps = if (l.phase == LanePhase.RESTING && l.laps.isNotEmpty()) {
                        val restDur = l.currentRestMillis(now)
                        l.laps.dropLast(1) + l.laps.last().copy(restMillis = restDur)
                    } else l.laps
                    val startAt = now + delayMs
                    l.copy(
                        phase = LanePhase.RUNNING,
                        startedAtRealtimeMs = startAt,
                        waveStartAtRealtimeMs = if (delayMs > 0L) startAt else 0L,
                        baseRestMillis = 0L,
                        restStartedAtRealtimeMs = 0L,
                        laps = updatedLaps
                    )
                }
            }
        }
    }

    fun pauseLane(laneId: Int) {
        val now = SystemClock.elapsedRealtime()
        buzz()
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
        buzz()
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
        buzz()
        updateLanes { list ->
            list.map { l ->
                if (l.id != laneId) l
                else {
                    val cum = l.currentElapsedMillis(now)
                    val prev = l.laps.lastOrNull()?.cumulativeMillis ?: 0L
                    val nextLaps = if (cum > prev) {
                        l.laps + LaneLap(cumulativeMillis = cum, splitMillis = cum - prev)
                    } else l.laps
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
        buzz()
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
                    laps = emptyList()
                )
            }
        }
    }

    fun saveAndRestLane(lane: StopwatchLane) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = lane.currentElapsedMillis(now)
        if (elapsed <= 0L) return
        val restMs = lane.currentRestMillis(now)
        buzz()
        // Transition immediately to REST for the next rep while saving asynchronously
        updateLanes { list ->
            list.map { l ->
                if (l.id != lane.id) l
                else l.copy(
                    phase = LanePhase.RESTING,
                    baseElapsedMillis = 0L,
                    startedAtRealtimeMs = 0L,
                    waveStartAtRealtimeMs = 0L,
                    baseRestMillis = 0L,
                    restStartedAtRealtimeMs = now,
                    laps = emptyList()
                )
            }
        }
        scope.launch {
            val msg = persistSingleLane(lane, elapsed, restMs, refreshAfter = true)
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── Top Poolside Control Bar ─────────────────────────────────────
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("CRONÓMETRO PRO", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
                        Text(
                            if (isRaceMode) "Modo Prova" else "Modo Treino",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SplashTheme.colors.textPrimary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onOpenPaceCalculator) {
                            Icon(Icons.Default.Calculate, contentDescription = "Calculadora", tint = SplashTheme.colors.aquatic)
                        }
                        IconButton(onClick = { showNotesDialog = true }) {
                            Icon(Icons.Default.EditNote, contentDescription = "Notas da série", tint = SplashTheme.colors.textPrimary)
                        }
                        IconButton(onClick = { showLogSheet = true }) {
                            Icon(Icons.Default.History, contentDescription = "Registo de treinos", tint = SplashTheme.colors.textPrimary)
                        }
                    }
                }
            }

            // ── Mode, Pool, Wave & Rest Settings Strip ───────────────────────
            item {
                SplashCard(contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Row 1: Training/Race + Pool 25/50m + Working Group
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = !isRaceMode,
                                    onClick = { isRaceMode = false },
                                    label = { Text("Treino") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = isRaceMode,
                                    onClick = { isRaceMode = true },
                                    label = { Text("Prova") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = poolMeters == 25,
                                    onClick = { poolMeters = 25 },
                                    label = { Text("25m") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = poolMeters == 50,
                                    onClick = { poolMeters = 50 },
                                    label = { Text("50m") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = waveIntervalSec > 0,
                                    onClick = {
                                        waveIntervalSec = when (waveIntervalSec) {
                                            0 -> 5
                                            5 -> 10
                                            else -> 0
                                        }
                                    },
                                    label = {
                                        Text(if (waveIntervalSec == 0) "Partida junta" else "Onda ${waveIntervalSec}s")
                                    }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = restTargetSec > 0,
                                    onClick = {
                                        restTargetSec = when (restTargetSec) {
                                            0 -> 15
                                            15 -> 30
                                            30 -> 45
                                            45 -> 60
                                            else -> 0
                                        }
                                    },
                                    label = {
                                        Text(if (restTargetSec == 0) "Descanso livre" else "Descanso ${restTargetSec}s")
                                    }
                                )
                            }
                        }

                        // Working Group selector
                        if (uiState.groups.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = workingGroupId == null,
                                        onClick = { workingGroupId = null },
                                        label = { Text("Todos os atletas") }
                                    )
                                }
                                items(uiState.groups, key = { it.id }) { g ->
                                    FilterChip(
                                        selected = workingGroupId == g.id,
                                        onClick = { workingGroupId = g.id },
                                        label = { Text(g.name) }
                                    )
                                }
                            }
                        }

                        // Common Style & Distance quick apply
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TIMER_STYLES) { st ->
                                FilterChip(
                                    selected = sharedStyle == st,
                                    onClick = {
                                        sharedStyle = st
                                        updateLanes { list -> list.map { if (it.phase == LanePhase.IDLE) it.copy(style = st) else it } }
                                    },
                                    label = { Text(strokeLabelPt(st), fontSize = 12.sp) }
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
                                    label = { Text("${d}m", fontSize = 12.sp) }
                                )
                            }
                        }

                        // Bulk Actions (Start All / Wave Start, Stop & Save All, Add Lane, Reset All)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    buzz()
                                    var waveIdx = 0
                                    updateLanes { list ->
                                        list.map { l ->
                                            if (l.phase == LanePhase.RUNNING) l
                                            else {
                                                val delayMs = waveIdx * waveIntervalSec * 1000L
                                                waveIdx++
                                                val startAt = now + delayMs
                                                l.copy(
                                                    phase = LanePhase.RUNNING,
                                                    startedAtRealtimeMs = startAt,
                                                    waveStartAtRealtimeMs = if (delayMs > 0L) startAt else 0L,
                                                    baseRestMillis = 0L,
                                                    restStartedAtRealtimeMs = 0L
                                                )
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerRun),
                                modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (waveIntervalSec > 0) "Onda ${waveIntervalSec}s" else "Iniciar Todos",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = {
                                    val now = SystemClock.elapsedRealtime()
                                    val toSave = lanes.mapNotNull { l ->
                                        val ms = l.currentElapsedMillis(now)
                                        if (ms > 0L) Triple(l, ms, l.currentRestMillis(now)) else null
                                    }
                                    if (toSave.isEmpty()) return@Button
                                    buzz()
                                    updateLanes { list ->
                                        list.map { l ->
                                            l.copy(
                                                phase = LanePhase.IDLE,
                                                baseElapsedMillis = 0L,
                                                startedAtRealtimeMs = 0L,
                                                baseRestMillis = 0L,
                                                restStartedAtRealtimeMs = 0L,
                                                waveStartAtRealtimeMs = 0L,
                                                laps = emptyList()
                                            )
                                        }
                                    }
                                    scope.launch {
                                        var savedCount = 0
                                        toSave.forEachIndexed { idx, (lane, ms, restMs) ->
                                            persistSingleLane(lane, ms, restMs, refreshAfter = idx == toSave.lastIndex)
                                            savedCount++
                                        }
                                        snackbarHostState.showSnackbar("Guardadas $savedCount pistas com sucesso!")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Parar & Guardar", fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val nextId = (lanes.maxOfOrNull { it.id } ?: 0) + 1
                                    updateLanes { it + StopwatchLane(id = nextId, style = sharedStyle, distanceMeters = sharedDistance) }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Nova Pista (${lanes.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val anyHasTime = lanes.any { it.phase != LanePhase.IDLE || it.baseElapsedMillis > 0L }
                                    if (anyHasTime) showResetAllConfirm = true
                                    else updateLanes { list -> list.map { it.copy(phase = LanePhase.IDLE, baseElapsedMillis = 0L, laps = emptyList()) } }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Repor Tudo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // ── Stopwatch Lanes ──────────────────────────────────────────────
            items(lanes, key = { it.id }) { lane ->
                val singleAthlete = if (lane.targetType == LaneTargetType.ATHLETES && lane.athleteIds.size == 1) {
                    athletesById[lane.athleteIds.first()]
                } else null
                val pbMillis = remember(singleAthlete, lane.style, lane.distanceMeters) {
                    singleAthlete?.personalBestMillis(lane.style, lane.distanceMeters)
                }

                StopwatchLaneCardV2(
                    lane = lane,
                    laneNumber = lanes.indexOfFirst { it.id == lane.id } + 1,
                    targetLabel = targetLabelFor(lane),
                    pbMillis = pbMillis,
                    poolMeters = poolMeters,
                    restTargetSec = restTargetSec,
                    tapCardForLap = prefs.tapCardForLap,
                    canRemove = lanes.size > 1,
                    nowProvider = { nowRealtimeState.longValue },
                    onPickTarget = { pickerLaneId = lane.id },
                    onPickDistance = { customDistanceLaneId = lane.id },
                    onOpenPb = {
                        if (singleAthlete != null) {
                            onOpenAthleteRecord(singleAthlete.id, lane.style, lane.distanceMeters)
                        }
                    },
                    onStart = { startLane(lane.id) },
                    onPause = { pauseLane(lane.id) },
                    onLap = { recordLap(lane.id) },
                    onRest = { startRest(lane.id) },
                    onSave = { saveAndRestLane(lane) },
                    onReset = { resetLane(lane.id) },
                    onRemove = {
                        if (lane.phase != LanePhase.IDLE || lane.baseElapsedMillis > 0L) {
                            removeLaneConfirm = lane
                        } else {
                            updateLanes { list -> list.filterNot { it.id == lane.id } }
                        }
                    }
                )
            }
        }
    }

    // Target Picker Sheet
    pickerLaneId?.let { laneId ->
        val lane = lanes.firstOrNull { it.id == laneId }
        if (lane != null) {
            LaneTargetPickerSheetV2(
                lane = lane,
                athletes = scopedAthletes,
                groups = uiState.groups,
                onApply = { targetType, athleteIds, groupId, subGroupId ->
                    updateLanes { list ->
                        list.map {
                            if (it.id != laneId) it
                            else it.copy(
                                targetType = targetType,
                                athleteIds = athleteIds,
                                targetGroupId = groupId,
                                targetSubGroupId = subGroupId
                            )
                        }
                    }
                    pickerLaneId = null
                },
                onDismiss = { pickerLaneId = null }
            )
        }
    }

    // Per-lane Style & Distance Picker
    customDistanceLaneId?.let { laneId ->
        val lane = lanes.firstOrNull { it.id == laneId }
        if (lane != null) {
            var styleSel by remember(lane) { mutableStateOf(lane.style) }
            var distText by remember(lane) { mutableStateOf(lane.distanceMeters.toString()) }
            AlertDialog(
                onDismissRequest = { customDistanceLaneId = null },
                containerColor = SplashTheme.colors.surface,
                title = { Text("Estilo e distância da pista", fontWeight = FontWeight.Black) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TIMER_STYLES) { st ->
                                FilterChip(selected = styleSel == st, onClick = { styleSel = st }, label = { Text(strokeLabelPt(st)) })
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TIMER_DISTANCES) { d ->
                                FilterChip(selected = distText == d.toString(), onClick = { distText = d.toString() }, label = { Text("${d}m") })
                            }
                        }
                        SplashTextField(value = distText, onValueChange = { distText = it.filter(Char::isDigit) }, label = "Distância personalizada (m)", keyboardType = KeyboardType.Number)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val meters = distText.toIntOrNull()?.coerceAtLeast(10) ?: lane.distanceMeters
                            updateLanes { list -> list.map { if (it.id == laneId) it.copy(style = styleSel, distanceMeters = meters) else it } }
                            customDistanceLaneId = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                    ) { Text("Aplicar") }
                },
                dismissButton = { TextButton(onClick = { customDistanceLaneId = null }) { Text("Cancelar") } }
            )
        }
    }

    // Session Notes Dialog
    if (showNotesDialog) {
        AlertDialog(
            onDismissRequest = { showNotesDialog = false },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Notas da sessão", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SplashTextField(value = sessionTitle, onValueChange = { sessionTitle = it }, label = "Título (ex: Série principal 4×100m)")
                    SplashTextField(value = sessionComment, onValueChange = { sessionComment = it }, label = "Comentário", singleLine = false)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showNotesDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
                ) { Text("Guardar") }
            }
        )
    }

    // Reset All Confirmation
    if (showResetAllConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Repor todas as pistas?", fontWeight = FontWeight.Black) },
            text = { Text("Os tempos ainda não guardados serão perdidos.") },
            confirmButton = {
                Button(
                    onClick = {
                        buzz()
                        updateLanes { list ->
                            list.map {
                                it.copy(
                                    phase = LanePhase.IDLE,
                                    baseElapsedMillis = 0L,
                                    startedAtRealtimeMs = 0L,
                                    baseRestMillis = 0L,
                                    restStartedAtRealtimeMs = 0L,
                                    waveStartAtRealtimeMs = 0L,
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

    // Remove Active Lane Confirmation
    removeLaneConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { removeLaneConfirm = null },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Fechar pista com tempo ativo?", fontWeight = FontWeight.Black) },
            text = { Text("Esta pista tem tempo registado ainda não guardado.") },
            confirmButton = {
                Button(
                    onClick = {
                        updateLanes { list -> list.filterNot { it.id == target.id } }
                        removeLaneConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                ) { Text("Fechar pista") }
            },
            dismissButton = { TextButton(onClick = { removeLaneConfirm = null }) { Text("Cancelar") } }
        )
    }

    // Training Log Sheet
    if (showLogSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            containerColor = SplashTheme.colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Registo de Cronometragens", style = MaterialTheme.typography.titleLarge)
                if (uiState.sessions.isEmpty()) {
                    Text("Ainda não existem cronometragens guardadas.", color = SplashTheme.colors.textMuted)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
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
                        scope.launch {
                            viewModel.deleteTimerTrainingSession(session, removeFromAthletes = false)
                            deleteSessionCandidate = null
                        }
                    }) { Text("Só do log") }
                    Button(
                        onClick = {
                            scope.launch {
                                viewModel.deleteTimerTrainingSession(session, removeFromAthletes = true)
                                deleteSessionCandidate = null
                            }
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
private fun StopwatchLaneCardV2(
    lane: StopwatchLane,
    laneNumber: Int,
    targetLabel: String,
    pbMillis: Long?,
    poolMeters: Int,
    restTargetSec: Int,
    tapCardForLap: Boolean,
    canRemove: Boolean,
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
        LanePhase.RUNNING -> "A CORRER"
        LanePhase.RESTING -> "DESCANSO"
        LanePhase.PAUSED -> "PAUSADO"
        LanePhase.IDLE -> "PRONTO"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SplashTheme.colors.surface,
        border = BorderStroke(
            width = if (lane.phase == LanePhase.RUNNING) 2.dp else 1.dp,
            color = if (lane.phase == LanePhase.IDLE) SplashTheme.colors.border else stateColor
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Top Header: Lane badge + Target picker + Style/Dist chip + Remove
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = stateColor.copy(alpha = 0.16f)) {
                    Text(
                        "P$laneNumber · $stateLabel",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = stateColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SplashTheme.colors.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onPickTarget)
                ) {
                    Text(
                        text = targetLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = SplashTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = strokeColor(lane.style).copy(alpha = 0.14f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onPickDistance)
                ) {
                    Text(
                        text = "${lane.distanceMeters}m ${strokeLabelPt(lane.style)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = strokeColor(lane.style),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                if (canRemove) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Remover pista", tint = SplashTheme.colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // PB Pill if 1 athlete assigned
            if (pbMillis != null) {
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

            // Isolated Leaf Live Clock Display (Huge poolside tap-for-lap zone!)
            LiveLaneClockDisplay(
                lane = lane,
                stateColor = stateColor,
                restTargetSec = restTargetSec,
                tapForLapEnabled = tapCardForLap && lane.phase == LanePhase.RUNNING,
                nowProvider = nowProvider,
                onTapClock = onLap
            )

            // Laps strip (shows exact pool split distances + pace)
            if (lane.laps.isNotEmpty()) {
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
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SplashTheme.colors.surfaceVariant
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(distLabel, fontSize = 10.sp, fontWeight = FontWeight.Black, color = SplashTheme.colors.aquatic)
                                TabularTimeText(formatMillisToSwimTime(lap.cumulativeMillis), fontSize = 13.sp)
                                TabularTimeText("+${formatMillisToSwimTime(lap.splitMillis)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = deltaColor)
                            }
                        }
                    }
                }
            }

            // Ergonomic >= 48dp Poolside Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (lane.phase) {
                    LanePhase.IDLE -> {
                        Button(
                            onClick = onStart,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerRun),
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("INICIAR", fontWeight = FontWeight.Black)
                        }
                    }
                    LanePhase.RUNNING -> {
                        Button(
                            onClick = onLap,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.aquatic),
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PARCIAL", fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                        Button(
                            onClick = onPause,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerPause),
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PAUSAR", fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                        FilledTonalIconButton(
                            onClick = onRest,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Icon(Icons.Default.HourglassBottom, contentDescription = "Descanso")
                        }
                    }
                    LanePhase.PAUSED -> {
                        Button(
                            onClick = onSave,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                            modifier = Modifier.weight(1.2f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("GUARDAR", fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onStart,
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Retomar", fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onReset, modifier = Modifier.size(50.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Repor", tint = SplashTheme.colors.textMuted)
                        }
                    }
                    LanePhase.RESTING -> {
                        Button(
                            onClick = onStart,
                            colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.timerRun),
                            modifier = Modifier.weight(1.2f).heightIn(min = 50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("PRÓXIMA SÉRIE", fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                        if (lane.baseElapsedMillis > 0L) {
                            OutlinedButton(
                                onClick = onSave,
                                modifier = Modifier.weight(0.9f).heightIn(min = 50.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) { Text("Guardar", fontWeight = FontWeight.Bold) }
                        }
                        IconButton(onClick = onReset, modifier = Modifier.size(50.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Repor", tint = SplashTheme.colors.textMuted)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated leaf composable: ONLY this subtree recomposes on the 50ms tick!
 */
@Composable
private fun LiveLaneClockDisplay(
    lane: StopwatchLane,
    stateColor: Color,
    restTargetSec: Int,
    tapForLapEnabled: Boolean,
    nowProvider: () -> Long,
    onTapClock: () -> Unit
) {
    val now = nowProvider()
    val waitingWave = lane.isWaitingForWave(now)
    val elapsedMs = lane.currentElapsedMillis(now)
    val restMs = lane.currentRestMillis(now)

    val paceLabel = if (elapsedMs > 500L && lane.phase != LanePhase.IDLE) {
        formatPacePer100m(elapsedMs, lane.distanceMeters)
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(stateColor.copy(alpha = if (lane.phase == LanePhase.IDLE) 0.06f else 0.11f))
            .then(if (tapForLapEnabled) Modifier.clickable(onClick = onTapClock) else Modifier)
            .padding(vertical = 14.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (waitingWave) {
                Text(
                    text = "PARTIDA EM ${lane.waveCountdownSec(now)}s",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    color = SplashTheme.colors.warning
                )
            } else if (lane.phase == LanePhase.RESTING) {
                val targetMs = restTargetSec * 1000L
                val isOverRest = targetMs > 0L && restMs >= targetMs
                Text(
                    text = if (isOverRest) "PARTIR AGORA!" else "DESCANSO",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isOverRest) SplashTheme.colors.success else SplashTheme.colors.timerRest
                )
                Text(
                    text = formatMillisToSwimTime(restMs),
                    style = TextStyle(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isOverRest) SplashTheme.colors.success else SplashTheme.colors.timerRest,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (targetMs > 0L && !isOverRest) {
                    val remSec = ((targetMs - restMs + 999L) / 1000L).coerceAtLeast(0L)
                    Text("Faltam ${remSec}s para a próxima série", fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                }
            } else {
                Text(
                    text = formatMillisToSwimTime(elapsedMs),
                    style = TextStyle(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Black,
                        color = SplashTheme.colors.textPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (paceLabel != null) {
                    Text(
                        text = if (tapForLapEnabled) "$paceLabel · Toca aqui para Parcial" else paceLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SplashTheme.colors.textSecondary
                    )
                } else if (tapForLapEnabled) {
                    Text("Toca aqui para marcar Parcial", fontSize = 11.sp, color = stateColor)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LaneTargetPickerSheetV2(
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

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SplashTheme.colors.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Atribuir pista", style = MaterialTheme.typography.titleLarge)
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
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(list, key = { it.id }) { a ->
                        val checked = a.id in selectedAthleteIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked) SplashTheme.colors.brandPrimary.copy(alpha = 0.12f) else SplashTheme.colors.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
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
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(groups, key = { it.id }) { g ->
                        val isGroupSel = selectedGroupId == g.id && selectedSubGroupId == null
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isGroupSel) SplashTheme.colors.brandPrimary.copy(alpha = 0.12f) else SplashTheme.colors.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedGroupId = g.id
                                    selectedSubGroupId = null
                                }
                        ) {
                            Text(
                                "${g.name} (${g.athleteIds.size} atletas)",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                        g.subGroups.forEach { sg ->
                            val isSubSel = selectedGroupId == g.id && selectedSubGroupId == sg.id
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSubSel) SplashTheme.colors.aquatic.copy(alpha = 0.16f) else SplashTheme.colors.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, top = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedGroupId = g.id
                                        selectedSubGroupId = sg.id
                                    }
                            ) {
                                Text("↳ ${sg.name} (${sg.skillLevel})", fontSize = 13.sp, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            }

            SplashPrimaryButton(
                text = "Confirmar pista",
                onClick = {
                    val finalType = if (mode == LaneTargetType.GROUP && selectedSubGroupId != null) LaneTargetType.SUBGROUP else mode
                    onApply(finalType, selectedAthleteIds.toList(), selectedGroupId, selectedSubGroupId)
                }
            )
        }
    }
}
