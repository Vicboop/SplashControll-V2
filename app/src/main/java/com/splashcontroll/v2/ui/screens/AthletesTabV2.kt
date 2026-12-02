package com.splashcontroll.v2.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.AppConfig
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AthletesTabV2(
    uiState: SplashUiState,
    viewModel: SplashViewModel,
    isCoach: Boolean,
    showGroups: Boolean,
    onShowGroupsChange: (Boolean) -> Unit,
    onCreateAthlete: () -> Unit,
    onCreateGroup: () -> Unit,
    onEditGroup: (String) -> Unit,
    onCompareAthletes: () -> Unit,
    onOpenAthleteDetails: (String) -> Unit,
    onStartTimerForGroup: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf<String?>(null) }
    var selectedMeters by remember { mutableStateOf<Int?>(null) }
    var onlyWithTimes by remember { mutableStateOf(false) }
    var sortByFastest by remember { mutableStateOf(false) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var exportAthleteId by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var archiveCandidate by remember { mutableStateOf<AuthRepository.AthleteProfile?>(null) }
    var deleteGroupCandidate by remember { mutableStateOf<AuthRepository.TrainingGroup?>(null) }
    var sessionsGroup by remember { mutableStateOf<AuthRepository.TrainingGroup?>(null) }
    var groupSessionsList by remember { mutableStateOf<List<AuthRepository.TimerTrainingSession>>(emptyList()) }
    var isLoadingGroupSessions by remember { mutableStateOf(false) }
    var deleteSessionCandidate by remember { mutableStateOf<AuthRepository.TimerTrainingSession?>(null) }

    val availableMeters = remember(uiState.athletes, selectedStyle) {
        val set = sortedSetOf<Int>()
        val styles = if (selectedStyle != null) listOf(selectedStyle!!) else recordStyles
        uiState.athletes.forEach { a ->
            styles.forEach { st ->
                a.swimEntries(st).forEach { e -> e.distanceMeters()?.let { set.add(it) } }
            }
        }
        set.toList()
    }

    val filteredAthletes = remember(
        uiState.athletes, searchQuery, selectedStyle, selectedMeters, onlyWithTimes, sortByFastest
    ) {
        val q = normalizeSearchText(searchQuery)
        val matched = uiState.athletes.filter { athlete ->
            val textOk = q.isEmpty() ||
                normalizeSearchText(athlete.name).contains(q) ||
                normalizeSearchText(athlete.email).contains(q) ||
                normalizeSearchText(athlete.mainStyle).contains(q) ||
                normalizeSearchText(strokeLabelPt(athlete.mainStyle)).contains(q)

            val styleOk = selectedStyle == null ||
                athlete.mainStyle.equals(selectedStyle, ignoreCase = true) ||
                athlete.swimEntries(selectedStyle!!).isNotEmpty()

            val metersOk = selectedMeters == null || run {
                val styles = if (selectedStyle != null) listOf(selectedStyle!!) else recordStyles
                styles.any { st -> athlete.personalBestMillis(st, selectedMeters!!) != null }
            }

            val hasTimesOk = !onlyWithTimes || recordStyles.any { st -> athlete.swimEntries(st).isNotEmpty() }
            textOk && styleOk && metersOk && hasTimesOk
        }

        if (sortByFastest) {
            matched.sortedBy { athlete ->
                val styles = if (selectedStyle != null) listOf(selectedStyle!!) else recordStyles
                val best = if (selectedMeters != null) {
                    styles.mapNotNull { athlete.personalBestMillis(it, selectedMeters!!) }.minOrNull()
                } else {
                    styles.flatMap { st ->
                        athlete.swimEntries(st).mapNotNull { parseSwimTimeMillis(it.time)?.takeIf { ms -> ms > 0L } }
                    }.minOrNull()
                }
                best ?: Long.MAX_VALUE
            }
        } else {
            matched.sortedBy { normalizeSearchText(it.name) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SplashTheme.colors.background)
    ) {
        // Header + Segmented Switch
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("EQUIPA", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
                    Text(
                        if (showGroups) "Grupos de Treino" else "Atletas (${filteredAthletes.size})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SplashTheme.colors.textPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCoach) {
                        FilledIconButton(
                            onClick = if (showGroups) onCreateGroup else onCreateAthlete,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = SplashTheme.colors.brandPrimary,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = if (showGroups) "Novo grupo" else "Novo atleta")
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Mais ações", tint = SplashTheme.colors.textPrimary)
                            }
                            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Comparar atletas") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null) },
                                    onClick = { showOverflowMenu = false; onCompareAthletes() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Unir atletas duplicados") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null) },
                                    onClick = { showOverflowMenu = false; showMergeDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Exportar recordes da equipa") },
                                    leadingIcon = { Icon(Icons.Default.IosShare, contentDescription = null) },
                                    onClick = { showOverflowMenu = false; exportAthleteId = null; showExportDialog = true }
                                )
                            }
                        }
                    }
                }
            }

            // Segmented Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SplashTheme.colors.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SegmentedPill("Atletas (${uiState.athletes.size})", !showGroups, Modifier.weight(1f)) { onShowGroupsChange(false) }
                SegmentedPill("Grupos (${uiState.groups.size})", showGroups, Modifier.weight(1f)) { onShowGroupsChange(true) }
            }

            if (!showGroups) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Pesquisar nome, email ou estilo…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Close, contentDescription = "Limpar") } }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedStyle == null,
                            onClick = { selectedStyle = null },
                            label = { Text("Todos") }
                        )
                    }
                    items(recordStyles) { st ->
                        FilterChip(
                            selected = selectedStyle == st,
                            onClick = { selectedStyle = if (selectedStyle == st) null else st },
                            label = { Text(strokeLabelPt(st)) }
                        )
                    }
                    if (availableMeters.isNotEmpty()) {
                        items(availableMeters) { m ->
                            FilterChip(
                                selected = selectedMeters == m,
                                onClick = { selectedMeters = if (selectedMeters == m) null else m },
                                label = { Text("${m}m") }
                            )
                        }
                    }
                    item {
                        FilterChip(
                            selected = onlyWithTimes,
                            onClick = { onlyWithTimes = !onlyWithTimes },
                            label = { Text("Com tempos") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = sortByFastest,
                            onClick = { sortByFastest = !sortByFastest },
                            label = { Text("Mais rápido") }
                        )
                    }
                }
            }
        }

        // Content list
        if (!showGroups) {
            if (filteredAthletes.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    SplashEmptyState(
                        icon = Icons.Default.PersonSearch,
                        title = if (uiState.athletes.isEmpty()) "Ainda sem atletas" else "Nenhum atleta encontrado",
                        subtitle = if (uiState.athletes.isEmpty()) "Cria o primeiro atleta para registar tempos, objetivos e recordes."
                        else "Tenta limpar a pesquisa ou os filtros aplicados.",
                        actionLabel = if (isCoach && uiState.athletes.isEmpty()) "Novo atleta" else null,
                        onAction = if (isCoach && uiState.athletes.isEmpty()) onCreateAthlete else null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredAthletes, key = { it.id }) { athlete ->
                        val highlightTime = remember(athlete, selectedStyle, selectedMeters) {
                            when {
                                selectedStyle != null && selectedMeters != null ->
                                    athlete.personalBestMillis(selectedStyle!!, selectedMeters!!)?.let(::formatMillisToSwimTime)
                                selectedMeters != null ->
                                    recordStyles.mapNotNull { athlete.personalBestMillis(it, selectedMeters!!) }.minOrNull()?.let(::formatMillisToSwimTime)
                                else -> null
                            }
                        }
                        var rowMenuOpen by remember { mutableStateOf(false) }

                        SplashCard(
                            onClick = { onOpenAthleteDetails(athlete.id) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SplashAvatar(
                                    name = athlete.name,
                                    photoBase64 = athlete.photoBase64,
                                    size = 48.dp,
                                    accentColor = strokeColor(athlete.mainStyle)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        athlete.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SplashTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        if (athlete.mainStyle.isNotBlank()) append(strokeLabelPt(athlete.mainStyle))
                                        if (athlete.goals.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${athlete.goals.size} obj.")
                                        }
                                        if (athlete.trainingHistory.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${athlete.trainingHistory.size} reg.")
                                        }
                                    }.ifBlank { "Sem registos" }
                                    Text(sub, style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                                }
                                if (highlightTime != null) {
                                    TabularTimeText(highlightTime, fontSize = 15.sp, color = SplashTheme.colors.brandPrimary)
                                }
                                if (isCoach) {
                                    Box {
                                        IconButton(onClick = { rowMenuOpen = true }) {
                                            Icon(Icons.Default.MoreVert, contentDescription = "Opções", tint = SplashTheme.colors.textMuted)
                                        }
                                        DropdownMenu(expanded = rowMenuOpen, onDismissRequest = { rowMenuOpen = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Ver perfil & recordes") },
                                                leadingIcon = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
                                                onClick = { rowMenuOpen = false; onOpenAthleteDetails(athlete.id) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Exportar / Partilhar") },
                                                leadingIcon = { Icon(Icons.Default.IosShare, contentDescription = null) },
                                                onClick = { rowMenuOpen = false; exportAthleteId = athlete.id; showExportDialog = true }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Remover atleta", color = SplashTheme.colors.error) },
                                                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = SplashTheme.colors.error) },
                                                onClick = { rowMenuOpen = false; archiveCandidate = athlete }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Groups List
            if (uiState.groups.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    SplashEmptyState(
                        icon = Icons.Default.Diversity3,
                        title = "Ainda sem grupos de treino",
                        subtitle = "Organiza os teus nadadores por escalão, pista ou horário para cronometrar mais depressa.",
                        actionLabel = if (isCoach) "Criar grupo" else null,
                        onAction = if (isCoach) onCreateGroup else null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.groups, key = { it.id }) { group ->
                        var expanded by remember { mutableStateOf(false) }
                        val members = remember(uiState.athletes, group.athleteIds) {
                            val idSet = group.athleteIds.toSet()
                            uiState.athletes.filter { it.id in idSet }
                        }

                        SplashCard(
                            modifier = Modifier.animateContentSize(),
                            onClick = { expanded = !expanded }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(group.name, style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                                    Text(
                                        "${members.size} atletas · ${group.schedule.size} horários",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SplashTheme.colors.textSecondary
                                    )
                                }
                                if (isCoach) {
                                    FilledTonalButton(
                                        onClick = { onStartTimerForGroup(group.id) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cronometrar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (group.schedule.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(group.schedule) { slot ->
                                        AssistChip(
                                            onClick = {},
                                            label = { Text("${slot.day} ${slot.time}", fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }

                            if (expanded) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = SplashTheme.colors.border)
                                Spacer(Modifier.height(10.dp))
                                if (members.isNotEmpty()) {
                                    Text("ATLETAS DO GRUPO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                                    Spacer(Modifier.height(6.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(members, key = { it.id }) { m ->
                                            AssistChip(
                                                onClick = { onOpenAthleteDetails(m.id) },
                                                label = { Text(m.name) }
                                            )
                                        }
                                    }
                                }
                                if (group.subGroups.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text("SUB-GRUPOS", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
                                    group.subGroups.forEach { sg ->
                                        Text(
                                            "• ${sg.name} (${sg.skillLevel}) — ${sg.athleteIds.size} atletas",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SplashTheme.colors.textSecondary
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            sessionsGroup = group
                                            scope.launch {
                                                isLoadingGroupSessions = true
                                                groupSessionsList = viewModel.getGroupTimerTrainingSessions(group.id)
                                                isLoadingGroupSessions = false
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Sessões", fontSize = 12.sp) }
                                    if (isCoach) {
                                        OutlinedButton(
                                            onClick = { onEditGroup(group.id) },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Editar", fontSize = 12.sp) }
                                        IconButton(onClick = { deleteGroupCandidate = group }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar grupo", tint = SplashTheme.colors.error)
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

    if (showExportDialog) {
        RecordsExportV2Dialog(
            athletes = uiState.athletes,
            athleteId = exportAthleteId,
            onDismiss = { showExportDialog = false }
        )
    }

    if (showMergeDialog) {
        MergeAthletesDialogV2(
            athletes = uiState.athletes,
            onConfirm = { sourceId, targetId ->
                scope.launch {
                    viewModel.mergeAthleteTimes(sourceId, targetId)
                    showMergeDialog = false
                }
            },
            onDismiss = { showMergeDialog = false }
        )
    }

    archiveCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { archiveCandidate = null },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Remover atleta?", fontWeight = FontWeight.Black) },
            text = { Text("Queres arquivar ${candidate.name} da tua equipa?") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.archiveAthlete(candidate.id)
                            archiveCandidate = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                ) { Text("Remover") }
            },
            dismissButton = { TextButton(onClick = { archiveCandidate = null }) { Text("Cancelar") } }
        )
    }

    deleteGroupCandidate?.let { g ->
        AlertDialog(
            onDismissRequest = { deleteGroupCandidate = null },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Apagar grupo?", fontWeight = FontWeight.Black) },
            text = { Text("O grupo \"${g.name}\" será apagado (os atletas mantêm-se na equipa).") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.deleteTrainingGroup(g.id)
                            deleteGroupCandidate = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                ) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { deleteGroupCandidate = null }) { Text("Cancelar") } }
        )
    }

    sessionsGroup?.let { group ->
        ModalBottomSheet(
            onDismissRequest = { sessionsGroup = null },
            containerColor = SplashTheme.colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Sessões · ${group.name}", style = MaterialTheme.typography.titleLarge)
                if (isLoadingGroupSessions) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SplashTheme.colors.brandPrimary)
                    }
                } else if (groupSessionsList.isEmpty()) {
                    Text("Ainda não existem sessões cronometradas neste grupo.", color = SplashTheme.colors.textMuted)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        items(groupSessionsList, key = { it.id.ifBlank { "${it.date}_${it.time}_${it.distance}" } }) { session ->
                            SplashCard(containerColor = SplashTheme.colors.surfaceVariant, contentPadding = PaddingValues(12.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${session.date} · ${session.distance} ${strokeLabelPt(session.style)}", fontWeight = FontWeight.Bold)
                                        Text(session.targetLabel, fontSize = 12.sp, color = SplashTheme.colors.textSecondary)
                                        if (session.title.isNotBlank()) Text(session.title, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                        if (session.laps.isNotEmpty()) Text("Parciais: ${session.laps.joinToString(" | ")}", fontSize = 11.sp, color = SplashTheme.colors.aquatic)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TabularTimeText(session.time, fontSize = 15.sp, color = SplashTheme.colors.brandPrimary)
                                        if (isCoach) {
                                            IconButton(onClick = { deleteSessionCandidate = session }) {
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
    }

    deleteSessionCandidate?.let { session ->
        AlertDialog(
            onDismissRequest = { deleteSessionCandidate = null },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Apagar registo de treino?", fontWeight = FontWeight.Black) },
            text = { Text("Queres apagar apenas do histórico do grupo ou também do histórico individual dos atletas?") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            viewModel.deleteTimerTrainingSession(session, removeFromAthletes = false)
                            groupSessionsList = groupSessionsList.filterNot { it.id == session.id }
                            deleteSessionCandidate = null
                        }
                    }) { Text("Só do registo") }
                    Button(
                        onClick = {
                            scope.launch {
                                viewModel.deleteTimerTrainingSession(session, removeFromAthletes = true)
                                groupSessionsList = groupSessionsList.filterNot { it.id == session.id }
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
private fun SegmentedPill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SplashTheme.colors.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
            fontSize = 13.sp,
            color = if (selected) SplashTheme.colors.brandPrimary else SplashTheme.colors.textSecondary
        )
    }
}

@Composable
private fun MergeAthletesDialogV2(
    athletes: List<AuthRepository.AthleteProfile>,
    onConfirm: (sourceId: String, targetId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var targetId by remember { mutableStateOf<String?>(null) }
    var sourceId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SplashTheme.colors.surface,
        title = { Text("Unir atletas duplicados", fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "1. Escolhe o atleta principal (a manter) e 2. o duplicado (cujos tempos serão transferidos).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SplashTheme.colors.textSecondary
                )
                Text("MANTER:", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.success)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(athletes) { a ->
                        FilterChip(
                            selected = targetId == a.id,
                            onClick = { targetId = a.id; if (sourceId == a.id) sourceId = null },
                            label = { Text(a.name) }
                        )
                    }
                }
                Text("UNIR E REMOVER:", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.error)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(athletes.filter { it.id != targetId }) { a ->
                        FilterChip(
                            selected = sourceId == a.id,
                            onClick = { sourceId = a.id },
                            label = { Text(a.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetId != null && sourceId != null,
                onClick = { onConfirm(sourceId!!, targetId!!) },
                colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary)
            ) { Text("Unir tempos") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
fun SettingsTabV2(
    uiState: SplashUiState,
    viewModel: SplashViewModel,
    isCoach: Boolean,
    onOpenProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onMfaSetup: () -> Unit,
    onCreateAthlete: () -> Unit,
    onTeamShare: () -> Unit,
    onCompareAthletes: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenRelays: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenCssConverter: () -> Unit,
    onPaceCalculator: () -> Unit,
    onLogout: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by AppPreferencesStore.prefs.collectAsState()
    val user = uiState.user
    var showBackupDialog by remember { mutableStateOf(false) }
    var showDeactivateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SplashTheme.colors.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("DEFINIÇÕES", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
            Text("Conta & Ferramentas", style = MaterialTheme.typography.headlineMedium, color = SplashTheme.colors.textPrimary)
        }

        // Profile Card
        item {
            SplashCard(onClick = onOpenProfile) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SplashAvatar(user?.name.orEmpty(), user?.photoBase64, size = 56.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                        Text(user?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SplashTheme.colors.brandPrimary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = if (isCoach) "TREINADOR" else "ATLETA",
                                style = MaterialTheme.typography.labelSmall,
                                color = SplashTheme.colors.brandPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SplashTheme.colors.textMuted)
                }
            }
        }

        // Quick Theme Switcher
        item {
            SplashSectionHeader("Tema visual")
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    val selected = prefs.themeMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { AppPreferencesStore.update { it.copy(themeMode = mode) } },
                        label = {
                            Text(
                                when (mode) {
                                    AppThemeMode.LIGHT -> "Claro"
                                    AppThemeMode.DARK -> "Escuro"
                                    AppThemeMode.POOLSIDE -> "Piscina"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Tools & Management
        item {
            SplashSectionHeader("Ferramentas & Equipa")
            Spacer(Modifier.height(6.dp))
            SplashCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                SettingsRowItem("Rankings & Pontos AQUA", Icons.Default.EmojiEvents, SplashTheme.colors.pbGold, onClick = onOpenLeaderboard)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem("Estafetas Inteligentes (4×)", Icons.Default.Diversity3, SplashTheme.colors.brandPrimary, onClick = onOpenRelays)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem("Planos de Treino", Icons.AutoMirrored.Filled.PlaylistPlay, SplashTheme.colors.aquatic, onClick = onOpenWorkouts)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem("Zonas CSS & Conversor 25m/50m", Icons.Default.Speed, SplashTheme.colors.success, onClick = onOpenCssConverter)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem("Calculadora de ritmo e parciais", Icons.Default.Calculate, SplashTheme.colors.aquatic, onClick = onPaceCalculator)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem("Comparar dois atletas", Icons.AutoMirrored.Filled.CompareArrows, SplashTheme.colors.warning, onClick = onCompareAthletes)
                if (isCoach) {
                    HorizontalDivider(color = SplashTheme.colors.border)
                    SettingsRowItem("Criar novo atleta", Icons.Default.PersonAdd, SplashTheme.colors.brandPrimary, onClick = onCreateAthlete)
                    HorizontalDivider(color = SplashTheme.colors.border)
                    SettingsRowItem("Link da equipa (Portal Web)", Icons.Default.Public, SplashTheme.colors.success, onClick = onTeamShare)
                    HorizontalDivider(color = SplashTheme.colors.border)
                    SettingsRowItem("Backup dos recordes (.txt)", Icons.Default.IosShare, SplashTheme.colors.pbGold, onClick = { showBackupDialog = true })
                }
            }
        }

        // Account & Security
        item {
            SplashSectionHeader("Conta & Atualizações")
            Spacer(Modifier.height(6.dp))
            SplashCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                SettingsRowItem("Perfil, preferências e atualizações", Icons.Default.Tune, SplashTheme.colors.textPrimary, onClick = onOpenProfile)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem("Alterar palavra-passe", Icons.Default.Lock, SplashTheme.colors.textPrimary, onClick = onChangePassword)
                HorizontalDivider(color = SplashTheme.colors.border)
                SettingsRowItem(
                    label = if (user?.isMfaEnabled == true) "Autenticação 2FA (Ativa)" else "Ativar autenticação 2FA",
                    icon = Icons.Default.Security,
                    tint = if (user?.isMfaEnabled == true) SplashTheme.colors.success else SplashTheme.colors.textPrimary,
                    onClick = onMfaSetup
                )
            }
        }

        // Session & Danger Zone
        item {
            SplashSecondaryButton(text = "Terminar sessão", icon = Icons.AutoMirrored.Filled.Logout, onClick = onLogout)
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = { showDeactivateDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Desativar conta", color = SplashTheme.colors.error, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "SplashControll V2 · v${AppConfig.versionName} (Independente da V1)",
                style = MaterialTheme.typography.labelSmall,
                color = SplashTheme.colors.textMuted,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }

    if (showBackupDialog) {
        RecordsExportV2Dialog(
            athletes = uiState.athletes,
            athleteId = null,
            onDismiss = { showBackupDialog = false }
        )
    }

    if (showDeactivateDialog) {
        AlertDialog(
            onDismissRequest = { showDeactivateDialog = false },
            containerColor = SplashTheme.colors.surface,
            title = { Text("Desativar conta?", fontWeight = FontWeight.Black) },
            text = { Text("A tua conta ficará desativada e a sessão será terminada imediatamente.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = viewModel.deactivateAccount()
                            showDeactivateDialog = false
                            if (res is AuthRepository.AuthResult.Success) onLogout()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.error)
                ) { Text("Desativar") }
            },
            dismissButton = { TextButton(onClick = { showDeactivateDialog = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun SettingsRowItem(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = SplashTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SplashTheme.colors.textMuted, modifier = Modifier.size(18.dp))
    }
}
