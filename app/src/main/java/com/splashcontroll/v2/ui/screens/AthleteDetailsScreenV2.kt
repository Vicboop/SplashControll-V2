package com.splashcontroll.v2.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AthleteDetailsScreenV2(
    athleteId: String,
    viewModel: SplashViewModel,
    initialTab: Int = 0,
    highlightStyle: String = "",
    highlightMeters: Int = 0,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val isCoach = viewModel.isCoach
    val athlete = uiState.athletes.firstOrNull { it.id == athleteId }

    var selectedTab by remember { mutableIntStateOf(if (highlightStyle.isNotBlank()) 1 else initialTab) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showEditAthleteSheet by remember { mutableStateOf(false) }
    var showAddGoalSheet by remember { mutableStateOf(false) }
    var addTimeMode by remember { mutableStateOf<Boolean?>(null) } // true = race, false = training
    var editPerfTarget by remember { mutableStateOf<Triple<String, Boolean, AuthRepository.PerformanceEntry>?>(null) }
    var editHistoryTarget by remember { mutableStateOf<AuthRepository.TrainingHistoryEntry?>(null) }
    var deleteHistoryCandidate by remember { mutableStateOf<AuthRepository.TrainingHistoryEntry?>(null) }
    var deletePerfCandidate by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Records tab state
    var recordsRaceMode by remember { mutableStateOf(false) }
    // History tab filters
    var historyPeriodDays by remember { mutableStateOf<Int?>(null) }
    var historyStyleFilter by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = SplashTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text(athlete?.name ?: "Detalhes do Atleta", fontWeight = FontWeight.Black, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    if (athlete != null) {
                        IconButton(onClick = { showExportDialog = true }) {
                            Icon(Icons.Default.IosShare, contentDescription = "Exportar recordes")
                        }
                        if (isCoach) {
                            IconButton(onClick = { showEditAthleteSheet = true }) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar atleta")
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SplashTheme.colors.background,
                    titleContentColor = SplashTheme.colors.textPrimary,
                    navigationIconContentColor = SplashTheme.colors.textPrimary,
                    actionIconContentColor = SplashTheme.colors.textPrimary
                )
            )
        }
    ) { innerPadding ->
        if (athlete == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Atleta não encontrado.", color = SplashTheme.colors.textSecondary)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Compact Hero Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SplashCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SplashAvatar(
                            name = athlete.name,
                            photoBase64 = athlete.photoBase64,
                            size = 60.dp,
                            accentColor = strokeColor(athlete.mainStyle)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(athlete.name, style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                            val chips = listOfNotNull(
                                athlete.mainStyle.takeIf { it.isNotBlank() }?.let(::strokeLabelPt),
                                athlete.gender.takeIf { it.isNotBlank() },
                                athlete.height.takeIf { it.isNotBlank() }?.let { "${it}cm" },
                                athlete.weight.takeIf { it.isNotBlank() }?.let { "${it}kg" },
                                athlete.bpm.takeIf { it.isNotBlank() }?.let { "$it bpm" }
                            )
                            if (chips.isNotEmpty()) {
                                Text(chips.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                            }
                        }
                    }
                    if (isCoach) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                AssistChip(
                                    onClick = { addTimeMode = false },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Treino") }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = { addTimeMode = true },
                                    leadingIcon = { Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Prova") }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = { showAddGoalSheet = true },
                                    leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Objetivo") }
                                )
                            }
                        }
                    }
                }

                // 4 Single-line Tabs (never break mid-word!)
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = SplashTheme.colors.background,
                    contentColor = SplashTheme.colors.brandPrimary
                ) {
                    listOf("Resumo", "Recordes", "Metas", "Histórico").forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Tab Body
            when (selectedTab) {
                0 -> SummaryAndProgressionTab(athlete)
                1 -> RecordsTabV2(
                    athlete = athlete,
                    isCoach = isCoach,
                    isRaceMode = recordsRaceMode,
                    onRaceModeChange = { recordsRaceMode = it },
                    highlightStyle = highlightStyle,
                    highlightMeters = highlightMeters,
                    onEdit = { style, race, entry -> editPerfTarget = Triple(style, race, entry) },
                    onDeleteTraining = { style, dist -> deletePerfCandidate = style to dist }
                )
                2 -> GoalsTabV2(
                    athlete = athlete,
                    isCoach = isCoach,
                    onAddGoal = { showAddGoalSheet = true },
                    onDeleteGoal = { style, dist, time ->
                        scope.launch { viewModel.deleteAthleteGoal(athlete.id, style, dist, time) }
                    }
                )
                3 -> HistoryTabV2(
                    athlete = athlete,
                    isCoach = isCoach,
                    periodDays = historyPeriodDays,
                    onPeriodChange = { historyPeriodDays = it },
                    styleFilter = historyStyleFilter,
                    onStyleFilterChange = { historyStyleFilter = it },
                    onEdit = { editHistoryTarget = it },
                    onDelete = { deleteHistoryCandidate = it }
                )
            }
        }
    }

    if (showExportDialog && athlete != null) {
        RecordsExportV2Dialog(athletes = uiState.athletes, athleteId = athlete.id, onDismiss = { showExportDialog = false })
    }

    if (showEditAthleteSheet && athlete != null) {
        EditAthleteInfoSheetV2(
            athlete = athlete,
            onSave = { name, birthDate, height, weight, bpm, gender, mainStyle, photo ->
                scope.launch {
                    viewModel.updateAthleteInfo(athlete.id, name, birthDate, height, weight, bpm, gender, mainStyle, photo)
                    showEditAthleteSheet = false
                }
            },
            onDismiss = { showEditAthleteSheet = false }
        )
    }

    if (showAddGoalSheet && athlete != null) {
        AddGoalSheetV2(
            onSave = { style, dist, time ->
                scope.launch {
                    viewModel.addAthleteGoal(athlete.id, style, dist, time)
                    showAddGoalSheet = false
                }
            },
            onDismiss = { showAddGoalSheet = false }
        )
    }

    addTimeMode?.let { isRace ->
        if (athlete != null) {
            AddTimeSheetV2(
                isRace = isRace,
                onSave = { style, distance, time, date, title, comment ->
                    scope.launch {
                        if (isRace) {
                            viewModel.saveRaceTime(athlete.id, style, distance, time, title, comment)
                        } else {
                            viewModel.saveTrainingTime(listOf(athlete.id), style, distance, time, date, title, comment)
                        }
                        addTimeMode = null
                    }
                },
                onDismiss = { addTimeMode = null }
            )
        }
    }

    editPerfTarget?.let { (style, isRace, entry) ->
        if (athlete != null) {
            EditEntrySheetV2(
                heading = "Editar ${if (isRace) "prova" else "recorde"} · ${entry.distance} ${strokeLabelPt(style)}",
                initialTime = entry.time,
                initialTitle = entry.title,
                initialComment = entry.comment,
                onSave = { newTime, newTitle, newComment ->
                    scope.launch {
                        viewModel.editTrainingEntry(
                            athleteId = athlete.id,
                            style = style,
                            distance = entry.distance,
                            newTime = newTime,
                            title = newTitle,
                            comment = newComment,
                            race = isRace,
                            originalEntry = entry
                        )
                        editPerfTarget = null
                    }
                },
                onDismiss = { editPerfTarget = null }
            )
        }
    }

    editHistoryTarget?.let { h ->
        if (athlete != null) {
            EditEntrySheetV2(
                heading = "Editar registo · ${h.distance} ${strokeLabelPt(h.style)}",
                initialTime = h.time,
                initialTitle = h.title,
                initialComment = h.comment,
                onSave = { newTime, newTitle, newComment ->
                    scope.launch {
                        viewModel.editHistoryEntry(athlete.id, h, newTime, newTitle, newComment)
                        editHistoryTarget = null
                    }
                },
                onDismiss = { editHistoryTarget = null }
            )
        }
    }

    deleteHistoryCandidate?.let { h ->
        if (athlete != null) {
            AlertDialog(
                onDismissRequest = { deleteHistoryCandidate = null },
                containerColor = SplashTheme.colors.surface,
                title = { Text("Apagar registo?", fontWeight = FontWeight.Black) },
                text = { Text("Queres apagar ${h.distance} ${strokeLabelPt(h.style)} (${h.time}) de ${h.date}?") },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                viewModel.deleteHistoryEntry(athlete.id, h)
                                deleteHistoryCandidate = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                    ) { Text("Apagar") }
                },
                dismissButton = { TextButton(onClick = { deleteHistoryCandidate = null }) { Text("Cancelar") } }
            )
        }
    }

    deletePerfCandidate?.let { (style, dist) ->
        if (athlete != null) {
            AlertDialog(
                onDismissRequest = { deletePerfCandidate = null },
                containerColor = SplashTheme.colors.surface,
                title = { Text("Apagar recorde de treino?", fontWeight = FontWeight.Black) },
                text = { Text("Queres remover o melhor tempo de treino em $dist ${strokeLabelPt(style)}?") },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                viewModel.deleteTrainingEntry(athlete.id, style, dist)
                                deletePerfCandidate = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                    ) { Text("Apagar") }
                },
                dismissButton = { TextButton(onClick = { deletePerfCandidate = null }) { Text("Cancelar") } }
            )
        }
    }
}

@Composable
private fun SummaryAndProgressionTab(athlete: AuthRepository.AthleteProfile) {
    // Available (style, meters) pairs with data for progression chart
    val availablePairs = remember(athlete) {
        val pairs = mutableSetOf<Pair<String, Int>>()
        athlete.trainingHistory.forEach { h ->
            val m = parseDistanceMeters(h.distance)
            if (h.style.isNotBlank() && m != null) pairs += h.style to m
        }
        recordStyles.forEach { st ->
            athlete.recordEntries(st, race = true).forEach { r ->
                r.distanceMeters()?.let { pairs += st to it }
            }
        }
        pairs.sortedWith(compareBy({ it.first }, { it.second }))
    }

    var selectedPair by remember(availablePairs) { mutableStateOf(availablePairs.firstOrNull()) }
    var inspectedIndex by remember(selectedPair) { mutableStateOf<Int?>(null) }
    val progressionPoints = remember(athlete, selectedPair) {
        selectedPair?.let { (st, m) -> computeProgressionPoints(athlete, st, m) } ?: emptyList()
    }
    val prefs by AppPreferencesStore.prefs.collectAsState()
    val poolCourse = if (prefs.defaultPoolMeters == 50) PoolCourse.LCM_50 else PoolCourse.SCM_25
    val bestAqua = remember(athlete, poolCourse) { AquaPointsCalculator.bestAquaScoreForAthlete(athlete, poolCourse) }
    val estimatedCss = remember(athlete) {
        val m400 = athlete.personalBestMillis("Freestyle", 400)
        val m200 = athlete.personalBestMillis("Freestyle", 200)
        if (m400 != null && m200 != null) CssCalculator.calculate(m400, m200) else null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AQUA Score & Estimated CSS KPI Strip
        if (bestAqua != null || estimatedCss != null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (bestAqua != null) {
                        SplashCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                            Text("MELHOR AQUA (${poolCourse.shortPt})", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.brandPrimary)
                            Spacer(Modifier.height(4.dp))
                            TabularTimeText("${bestAqua.first} pts", fontSize = 22.sp, color = SplashTheme.colors.brandPrimary)
                            Text("${bestAqua.third}m ${strokeLabelPt(bestAqua.second)}", fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                        }
                    }
                    if (estimatedCss != null) {
                        SplashCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                            Text("CSS ESTIMADO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.aquatic)
                            Spacer(Modifier.height(4.dp))
                            TabularTimeText(formatMillisToSwimTime(estimatedCss.cssPacePer100mMillis), fontSize = 22.sp, color = SplashTheme.colors.aquatic)
                            Text("por 100m (400/200)", fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                        }
                    }
                }
            }
        }

        // Interactive Touch-Inspectable Progression Chart Card
        item {
            SplashCard {
                Text("EVOLUÇÃO DE TEMPOS (TOCA NUM PONTO)", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
                Spacer(Modifier.height(6.dp))
                if (availablePairs.isEmpty()) {
                    Text("Regista tempos de treino ou prova para ver o gráfico de evolução.", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textMuted)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availablePairs) { pair ->
                            FilterChip(
                                selected = selectedPair == pair,
                                onClick = { selectedPair = pair },
                                label = { Text("${pair.second}m ${strokeLabelPt(pair.first)}", fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (progressionPoints.size < 2) {
                        val only = progressionPoints.firstOrNull()
                        Text(
                            if (only != null) "Registo atual: ${formatMillisToSwimTime(only.timeMillis)} (${only.dateLabel}). Adiciona mais um registo nesta prova para desenhar a curva de evolução."
                            else "Sem pontos com data válida para esta prova.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SplashTheme.colors.textSecondary
                        )
                    } else {
                        val firstMs = progressionPoints.first().timeMillis
                        val bestMs = progressionPoints.minOf { it.timeMillis }
                        val latestMs = progressionPoints.last().timeMillis
                        val improvement = latestMs - firstMs
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("MELHOR MARCA", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                                TabularTimeText(formatMillisToSwimTime(bestMs), fontSize = 18.sp, color = SplashTheme.colors.success)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("EVOLUÇÃO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                                TabularTimeText(
                                    formatMillisCompactDelta(improvement),
                                    fontSize = 16.sp,
                                    color = if (improvement <= 0L) SplashTheme.colors.success else SplashTheme.colors.error
                                )
                            }
                        }

                        // Inspected point pill
                        val activePoint = inspectedIndex?.let { progressionPoints.getOrNull(it) }
                        if (activePoint != null && selectedPair != null) {
                            Spacer(Modifier.height(8.dp))
                            Surface(shape = RoundedCornerShape(10.dp), color = SplashTheme.colors.surfaceVariant) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            "${activePoint.dateLabel} · ${if (activePoint.isRace) "Prova" else "Treino"}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (activePoint.isRace) SplashTheme.colors.pbGold else SplashTheme.colors.brandPrimary
                                        )
                                        if (activePoint.title.isNotBlank()) {
                                            Text(activePoint.title, fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        TabularTimeText(formatMillisToSwimTime(activePoint.timeMillis), fontSize = 15.sp)
                                        formatPacePer100m(activePoint.timeMillis, selectedPair!!.second)?.let {
                                            Text(it, fontSize = 10.sp, color = SplashTheme.colors.textMuted)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        val lineColor = SplashTheme.colors.brandPrimary
                        val areaTop = SplashTheme.colors.brandAccent.copy(alpha = 0.28f)
                        val areaBottom = Color.Transparent
                        val raceColor = SplashTheme.colors.pbGold
                        val gridColor = SplashTheme.colors.border
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .pointerInput(progressionPoints) {
                                    detectTapGestures { tapOffset ->
                                        val padX = 16.dp.toPx()
                                        val w = (size.width - padX * 2).coerceAtLeast(1f)
                                        val bestIdx = progressionPoints.indices.minByOrNull { idx ->
                                            val x = padX + (w * idx / (progressionPoints.size - 1).coerceAtLeast(1))
                                            abs(tapOffset.x - x)
                                        }
                                        inspectedIndex = bestIdx
                                    }
                                }
                        ) {
                            val minVal = progressionPoints.minOf { it.timeMillis }.toFloat()
                            val maxVal = progressionPoints.maxOf { it.timeMillis }.toFloat()
                            val span = (maxVal - minVal).coerceAtLeast(100f)
                            val padX = 16.dp.toPx()
                            val padY = 16.dp.toPx()
                            val w = size.width - padX * 2
                            val h = size.height - padY * 2

                            for (i in 0..2) {
                                val y = padY + (h * i / 2f)
                                drawLine(gridColor, Offset(padX, y), Offset(size.width - padX, y), strokeWidth = 1.dp.toPx())
                            }

                            val coords = progressionPoints.mapIndexed { idx, pt ->
                                val x = padX + (w * idx / (progressionPoints.size - 1).coerceAtLeast(1))
                                val normalized = (pt.timeMillis.toFloat() - minVal) / span
                                val y = padY + normalized * h
                                Offset(x, y) to pt
                            }

                            val areaPath = Path().apply {
                                moveTo(coords.first().first.x, padY + h)
                                coords.forEach { (pos, _) -> lineTo(pos.x, pos.y) }
                                lineTo(coords.last().first.x, padY + h)
                                close()
                            }
                            drawPath(areaPath, brush = Brush.verticalGradient(listOf(areaTop, areaBottom)))

                            val linePath = Path().apply {
                                coords.forEachIndexed { idx, (pos, _) ->
                                    if (idx == 0) moveTo(pos.x, pos.y) else lineTo(pos.x, pos.y)
                                }
                            }
                            drawPath(linePath, color = lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                            coords.forEachIndexed { idx, (pos, pt) ->
                                val isInspected = inspectedIndex == idx
                                if (isInspected) {
                                    drawLine(lineColor.copy(alpha = 0.45f), Offset(pos.x, padY), Offset(pos.x, padY + h), strokeWidth = 1.5.dp.toPx())
                                }
                                drawCircle(
                                    color = if (pt.isRace) raceColor else lineColor,
                                    radius = if (isInspected) 7.dp.toPx() else 5.dp.toPx(),
                                    center = pos
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(progressionPoints.first().dateLabel, style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                            Text("↑ Mais rápido", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.success)
                            Text(progressionPoints.last().dateLabel, style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                        }
                    }
                }
            }
        }

        // Athlete Info Card
        item {
            SplashCard {
                Text("DADOS DO ATLETA", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.textMuted)
                Spacer(Modifier.height(8.dp))
                BioRow("Email", athlete.email.ifBlank { "Sem conta de acesso" })
                BioRow("Data de nascimento", athlete.birthDate.ifBlank { "—" })
                BioRow("Género", athlete.gender.ifBlank { "—" })
                BioRow("Altura / Peso", "${athlete.height.ifBlank { "—" }} cm · ${athlete.weight.ifBlank { "—" }} kg")
                BioRow("BPM Máximo", athlete.bpm.ifBlank { "—" })
                BioRow("Último treino", athlete.lastTrainingDate.ifBlank { "—" })
            }
        }
    }
}

@Composable
private fun BioRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
    }
}

@Composable
private fun RecordsTabV2(
    athlete: AuthRepository.AthleteProfile,
    isCoach: Boolean,
    isRaceMode: Boolean,
    onRaceModeChange: (Boolean) -> Unit,
    highlightStyle: String,
    highlightMeters: Int,
    onEdit: (style: String, race: Boolean, entry: AuthRepository.PerformanceEntry) -> Unit,
    onDeleteTraining: (style: String, distance: String) -> Unit
) {
    val bySeason = remember(athlete) { athlete.raceResultsBySeason() }
    val trainingByStyle = remember(athlete) {
        recordStyles.mapNotNull { st ->
            val bests = bestRecords(athlete.recordEntries(st, race = false), st, race = false)
            if (bests.isNotEmpty()) st to bests else null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isRaceMode, onClick = { onRaceModeChange(false) }, label = { Text("Melhores de Treino") })
                FilterChip(selected = isRaceMode, onClick = { onRaceModeChange(true) }, label = { Text("Resultados de Prova") })
            }
        }

        if (isRaceMode) {
            if (bySeason.isEmpty()) {
                item {
                    SplashEmptyState(
                        icon = Icons.Default.EmojiEvents,
                        title = "Sem provas registadas",
                        subtitle = "Adiciona tempos de competição para acompanhar resultados por época."
                    )
                }
            } else {
                bySeason.forEach { (season, byStyle) ->
                    item {
                        Text("ÉPOCA $season", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.pbGold)
                    }
                    byStyle.forEach { (style, entries) ->
                        item {
                            SplashCard {
                                Text(strokeLabelPt(style), fontWeight = FontWeight.Black, color = strokeColor(style))
                                Spacer(Modifier.height(8.dp))
                                entries.forEachIndexed { idx, entry ->
                                    RecordEntryRow(
                                        style = style,
                                        gender = athlete.gender,
                                        entry = entry,
                                        isHighlighted = style.equals(highlightStyle, true) && entry.distanceMeters() == highlightMeters,
                                        canEdit = isCoach,
                                        onEdit = { onEdit(style, true, entry) },
                                        onDelete = null
                                    )
                                    if (idx < entries.lastIndex) HorizontalDivider(color = SplashTheme.colors.border.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (trainingByStyle.isEmpty()) {
                item {
                    SplashEmptyState(
                        icon = Icons.Default.Timer,
                        title = "Sem recordes de treino",
                        subtitle = "Usa o Cronómetro ou adiciona tempos manualmente para preencher os recordes."
                    )
                }
            } else {
                items(trainingByStyle) { (style, bests) ->
                    SplashCard {
                        Text(strokeLabelPt(style), fontWeight = FontWeight.Black, color = strokeColor(style))
                        Spacer(Modifier.height(8.dp))
                        bests.forEachIndexed { idx, (meters, entry) ->
                            RecordEntryRow(
                                style = style,
                                gender = athlete.gender,
                                entry = entry,
                                isHighlighted = style.equals(highlightStyle, true) && meters == highlightMeters,
                                canEdit = isCoach,
                                onEdit = { onEdit(style, false, entry) },
                                onDelete = if (isCoach) ({ onDeleteTraining(style, entry.distance) }) else null
                            )
                            if (idx < bests.lastIndex) HorizontalDivider(color = SplashTheme.colors.border.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordEntryRow(
    style: String,
    gender: String,
    entry: AuthRepository.PerformanceEntry,
    isHighlighted: Boolean,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val prefs by AppPreferencesStore.prefs.collectAsState()
    val aquaPts = remember(style, gender, entry.distance, entry.time, prefs.defaultPoolMeters) {
        val m = entry.distanceMeters() ?: return@remember null
        val ms = parseSwimTimeMillis(entry.time) ?: return@remember null
        val course = if (prefs.defaultPoolMeters == 50) PoolCourse.LCM_50 else PoolCourse.SCM_25
        AquaPointsCalculator.computePoints(style, m, ms, course, AquaPointsCalculator.inferSex(gender))
    }
    val pace = remember(entry.time, entry.distance) { formatPacePer100m(entry.time, entry.distance) }
    val physio = remember(entry) {
        listOfNotNull(
            entry.lactate.takeIf { it.isNotBlank() }?.let { "Lactato: $it" },
            entry.bpmAvg.takeIf { it.isNotBlank() }?.let { "BPM méd: $it" },
            entry.bpmMax.takeIf { it.isNotBlank() }?.let { "BPM máx: $it" }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isHighlighted) Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SplashTheme.colors.brandPrimary.copy(alpha = 0.1f))
                    .padding(8.dp)
                else Modifier.padding(vertical = 8.dp)
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Line 1: Distance + AQUA badge on left | Time + Edit/Delete icons on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = entry.distance,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = SplashTheme.colors.textPrimary
                )
                if (aquaPts != null) {
                    Surface(shape = RoundedCornerShape(6.dp), color = SplashTheme.colors.brandPrimary.copy(alpha = 0.14f)) {
                        Text(
                            text = "$aquaPts AQUA",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            color = SplashTheme.colors.brandPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TabularTimeText(entry.time, fontSize = 17.sp, color = SplashTheme.colors.brandPrimary)
                if (canEdit) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar", tint = SplashTheme.colors.textSecondary, modifier = Modifier.size(17.dp))
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar", tint = SplashTheme.colors.error, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }

        // Line 2: Clean date on left | Pace /100m on right (NEVER wraps vertically!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = entry.date.ifBlank { "Sem data" },
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                color = SplashTheme.colors.textMuted
            )
            if (pace != null) {
                Text(
                    text = pace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    color = SplashTheme.colors.textSecondary
                )
            }
        }

        if (physio.isNotEmpty()) {
            Text(physio.joinToString(" · "), fontSize = 10.sp, color = SplashTheme.colors.aquatic)
        }
    }
}

@Composable
private fun GoalsTabV2(
    athlete: AuthRepository.AthleteProfile,
    isCoach: Boolean,
    onAddGoal: () -> Unit,
    onDeleteGoal: (style: String, distance: String, time: String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (athlete.goals.isEmpty()) {
            item {
                SplashEmptyState(
                    icon = Icons.Default.Flag,
                    title = "Sem objetivos definidos",
                    subtitle = "Define metas de tempo por estilo e distância para acompanhar o progresso automaticamente face aos recordes.",
                    actionLabel = if (isCoach) "Adicionar objetivo" else null,
                    onAction = if (isCoach) onAddGoal else null
                )
            }
        } else {
            items(athlete.goals) { goal ->
                val style = goal["style"].orEmpty()
                val distStr = goal["distance"].orEmpty()
                val targetStr = goal["time"].orEmpty()
                val meters = parseDistanceMeters(distStr)
                val goalMs = parseSwimTimeMillis(targetStr) ?: 0L
                val bestMs = if (meters != null) athlete.personalBestMillis(style, meters) else null
                val progress = remember(goalMs, bestMs) { computeGoalProgress(goalMs, bestMs) }
                val barColor = if (progress.achieved) SplashTheme.colors.success else SplashTheme.colors.brandPrimary

                SplashCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$distStr ${strokeLabelPt(style)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = strokeColor(style)
                            )
                            Text(
                                text = progress.statusLabelPt,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = barColor
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("OBJETIVO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                            TabularTimeText(targetStr, fontSize = 17.sp, color = SplashTheme.colors.textPrimary)
                        }
                        if (isCoach) {
                            IconButton(onClick = { onDeleteGoal(style, distStr, targetStr) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remover objetivo", tint = SplashTheme.colors.error)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = barColor,
                        trackColor = SplashTheme.colors.surfaceVariant
                    )
                    if (bestMs != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Melhor marca atual: ${formatMillisToSwimTime(bestMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SplashTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTabV2(
    athlete: AuthRepository.AthleteProfile,
    isCoach: Boolean,
    periodDays: Int?,
    onPeriodChange: (Int?) -> Unit,
    styleFilter: String?,
    onStyleFilterChange: (String?) -> Unit,
    onEdit: (AuthRepository.TrainingHistoryEntry) -> Unit,
    onDelete: (AuthRepository.TrainingHistoryEntry) -> Unit
) {
    val cutoffMillis = remember(periodDays) {
        periodDays?.let { days ->
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -days) }.timeInMillis
        }
    }

    val filtered = remember(athlete.trainingHistory, cutoffMillis, styleFilter) {
        athlete.trainingHistory.filter { h ->
            val styleOk = styleFilter == null || h.style.equals(styleFilter, ignoreCase = true)
            val dateOk = cutoffMillis == null || (parseDateDdMmYyyyToMillis(h.date) ?: 0L) >= cutoffMillis
            styleOk && dateOk
        }.sortedByDescending { parseDateDdMmYyyyToMillis(it.date) ?: 0L }
    }

    val groupedByDate = remember(filtered) {
        filtered.groupBy { it.date.ifBlank { "Sem data" } }.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(null to "Todos", 7 to "7D", 30 to "30D", 90 to "3M").forEach { (days, label) ->
                    item {
                        FilterChip(
                            selected = periodDays == days,
                            onClick = { onPeriodChange(days) },
                            label = { Text(label) }
                        )
                    }
                }
                items(recordStyles) { st ->
                    FilterChip(
                        selected = styleFilter == st,
                        onClick = { onStyleFilterChange(if (styleFilter == st) null else st) },
                        label = { Text(strokeLabelPt(st)) }
                    )
                }
            }
        }

        if (groupedByDate.isEmpty()) {
            item {
                SplashEmptyState(
                    icon = Icons.Default.History,
                    title = "Sem histórico para este filtro",
                    subtitle = "Os tempos cronometrados e adicionados aparecem aqui por data."
                )
            }
        } else {
            items(groupedByDate) { (dateStr, entries) ->
                val dayMeters = entries.sumOf { parseDistanceMeters(it.distance) ?: 0 }
                SplashCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(dateStr, style = MaterialTheme.typography.titleMedium, color = SplashTheme.colors.textPrimary)
                        Text("${dayMeters}m · ${entries.size} reg.", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.brandPrimary)
                    }
                    Spacer(Modifier.height(8.dp))
                    entries.forEachIndexed { idx, h ->
                        val m = parseDistanceMeters(h.distance)
                        val pbMs = if (m != null) athlete.personalBestMillis(h.style, m) else null
                        val entryMs = parseSwimTimeMillis(h.time)
                        val isPb = pbMs != null && entryMs != null && entryMs <= pbMs

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${h.distance} ${strokeLabelPt(h.style)}", fontWeight = FontWeight.Bold, color = strokeColor(h.style), fontSize = 13.sp)
                                    if (isPb) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = SplashTheme.colors.pbGold.copy(alpha = 0.16f)) {
                                            Text("PB", fontSize = 10.sp, fontWeight = FontWeight.Black, color = SplashTheme.colors.pbGold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                        }
                                    }
                                }
                                if (h.title.isNotBlank()) Text(h.title, fontSize = 12.sp, color = SplashTheme.colors.textSecondary)
                                if (h.comment.isNotBlank()) Text(h.comment, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                if (h.laps.isNotEmpty()) Text("Parciais: ${h.laps.joinToString(" | ")}", fontSize = 10.sp, color = SplashTheme.colors.aquatic)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TabularTimeText(h.time, fontSize = 15.sp)
                                formatPacePer100m(h.time, h.distance)?.let {
                                    Text(it, fontSize = 10.sp, color = SplashTheme.colors.textMuted)
                                }
                            }
                            if (isCoach) {
                                IconButton(onClick = { onEdit(h) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(18.dp), tint = SplashTheme.colors.textSecondary)
                                }
                                IconButton(onClick = { onDelete(h) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar", modifier = Modifier.size(18.dp), tint = SplashTheme.colors.error)
                                }
                            }
                        }
                        if (idx < entries.lastIndex) HorizontalDivider(color = SplashTheme.colors.border.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTimeSheetV2(
    isRace: Boolean,
    onSave: (style: String, distance: String, time: String, date: String?, title: String, comment: String) -> Unit,
    onDismiss: () -> Unit
) {
    var style by remember { mutableStateOf("Freestyle") }
    var distance by remember { mutableStateOf("100m") }
    var time by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())) }
    var title by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    SplashModalSheet(onDismiss = onDismiss) {
        Text(if (isRace) "Adicionar resultado de prova" else "Adicionar tempo de treino", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val styles = if (isRace) recordStyles else recordStyles.filterNot { it == "Open Water" }
            items(styles) { st ->
                FilterChip(selected = style == st, onClick = { style = st }, label = { Text(strokeLabelPt(st)) })
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("25m", "50m", "100m", "200m", "400m", "800m", "1500m")) { d ->
                FilterChip(selected = distance == d, onClick = { distance = d }, label = { Text(d) })
            }
        }
        SplashDistanceField(value = distance, onValueChange = { distance = it }, label = "Distância")
        SplashSwimTimeField(value = time, onValueChange = { time = it; error = "" }, label = "Tempo (min:seg.cc)")
        if (!isRace) {
            SplashDateField(value = date, onValueChange = { date = it }, label = "Data (DD/MM/AAAA)")
        }
        SplashTextField(value = title, onValueChange = { title = it }, label = if (isRace) "Nome da competição (opcional)" else "Título da série (opcional)")
        SplashTextField(value = comment, onValueChange = { comment = it }, label = "Notas / comentário (opcional)", singleLine = false)
        SplashStatusBanner(error, isError = true)
        SplashPrimaryButton(
            text = "Guardar tempo",
            onClick = {
                if (distance.filter(Char::isDigit).isEmpty()) {
                    error = "Indica uma distância válida."
                    return@SplashPrimaryButton
                }
                if (parseSwimTimeMillis(time) == null) {
                    error = "Indica um tempo válido (ex: 10245 → 1:02.45)."
                    return@SplashPrimaryButton
                }
                onSave(style, distance.trim().let { if (it.endsWith("m", true)) it else "${it}m" }, time.trim(), date.trim(), title.trim(), comment.trim())
            }
        )
    }
}

@Composable
private fun AddGoalSheetV2(
    onSave: (style: String, distance: String, time: String) -> Unit,
    onDismiss: () -> Unit
) {
    var style by remember { mutableStateOf("Freestyle") }
    var distance by remember { mutableStateOf("100m") }
    var time by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    SplashModalSheet(onDismiss = onDismiss) {
        Text("Novo objetivo", style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(recordStyles) { st ->
                FilterChip(selected = style == st, onClick = { style = st }, label = { Text(strokeLabelPt(st)) })
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("50m", "100m", "200m", "400m")) { d ->
                FilterChip(selected = distance == d, onClick = { distance = d }, label = { Text(d) })
            }
        }
        SplashDistanceField(value = distance, onValueChange = { distance = it }, label = "Distância")
        SplashSwimTimeField(value = time, onValueChange = { time = it; error = "" }, label = "Tempo alvo (min:seg.cc)")
        SplashStatusBanner(error, isError = true)
        SplashPrimaryButton(
            text = "Guardar objetivo",
            onClick = {
                if (distance.filter(Char::isDigit).isEmpty()) {
                    error = "Indica uma distância válida."
                    return@SplashPrimaryButton
                }
                if (parseSwimTimeMillis(time) == null) {
                    error = "Indica um tempo alvo válido."
                    return@SplashPrimaryButton
                }
                onSave(style, distance.trim(), time.trim())
            }
        )
    }
}

@Composable
private fun EditEntrySheetV2(
    heading: String,
    initialTime: String,
    initialTitle: String,
    initialComment: String,
    onSave: (time: String, title: String, comment: String) -> Unit,
    onDismiss: () -> Unit
) {
    var time by remember { mutableStateOf(initialTime) }
    var title by remember { mutableStateOf(initialTitle) }
    var comment by remember { mutableStateOf(initialComment) }
    var error by remember { mutableStateOf("") }

    SplashModalSheet(onDismiss = onDismiss) {
        Text(heading, style = MaterialTheme.typography.titleLarge)
        SplashSwimTimeField(value = time, onValueChange = { time = it; error = "" }, label = "Tempo (min:seg.cc)")
        SplashTextField(value = title, onValueChange = { title = it }, label = "Título / prova")
        SplashTextField(value = comment, onValueChange = { comment = it }, label = "Comentário", singleLine = false)
        SplashStatusBanner(error, isError = true)
        SplashPrimaryButton(
            text = "Guardar alterações",
            onClick = {
                if (parseSwimTimeMillis(time) == null) {
                    error = "Indica um tempo válido."
                    return@SplashPrimaryButton
                }
                onSave(time.trim(), title.trim(), comment.trim())
            }
        )
    }
}

@Composable
private fun EditAthleteInfoSheetV2(
    athlete: AuthRepository.AthleteProfile,
    onSave: (name: String, birthDate: String, height: String, weight: String, bpm: String, gender: String, mainStyle: String, photo: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(athlete.name) }
    var birthDate by remember { mutableStateOf(athlete.birthDate) }
    var height by remember { mutableStateOf(athlete.height) }
    var weight by remember { mutableStateOf(athlete.weight) }
    var bpm by remember { mutableStateOf(athlete.bpm) }
    var gender by remember { mutableStateOf(athlete.gender.ifBlank { "Masculino" }) }
    var mainStyle by remember { mutableStateOf(athlete.mainStyle.ifBlank { "Freestyle" }) }
    var photoBase64 by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch { photoBase64 = encodeUriToBase64Avatar(context, uri) }
        }
    }

    SplashModalSheet(onDismiss = onDismiss) {
        Text("Editar atleta", style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SplashAvatar(name, photoBase64 ?: athlete.photoBase64, size = 56.dp, onClick = { picker.launch("image/*") })
            OutlinedButton(onClick = { picker.launch("image/*") }) { Text("Alterar foto") }
        }
        SplashTextField(value = name, onValueChange = { name = it }, label = "Nome")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Masculino", "Feminino").forEach { g ->
                FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g) })
            }
        }
        Text("Estilo principal", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(recordStyles) { st ->
                FilterChip(selected = mainStyle == st, onClick = { mainStyle = st }, label = { Text(strokeLabelPt(st)) })
            }
        }
        SplashDateField(value = birthDate, onValueChange = { birthDate = it }, label = "Data de nascimento")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SplashTextField(value = height, onValueChange = { height = it.filter(Char::isDigit).take(3) }, label = "Altura (cm)", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
            SplashTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' }.take(5) }, label = "Peso (kg)", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
        }
        SplashTextField(value = bpm, onValueChange = { bpm = it.filter(Char::isDigit).take(3) }, label = "BPM máximo", keyboardType = KeyboardType.Number)
        SplashPrimaryButton(
            text = "Guardar perfil",
            enabled = name.isNotBlank(),
            onClick = { onSave(name.trim(), birthDate.trim(), height.trim(), weight.trim(), bpm.trim(), gender, mainStyle, photoBase64) }
        )
    }
}
