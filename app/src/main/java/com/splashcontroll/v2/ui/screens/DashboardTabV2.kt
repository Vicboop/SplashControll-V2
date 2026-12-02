package com.splashcontroll.v2.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.*
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardTabV2(
    uiState: SplashUiState,
    isCoach: Boolean,
    onRefresh: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPaceCalculator: () -> Unit,
    onOpenTimer: (groupId: String?) -> Unit,
    onOpenAthletes: (showGroups: Boolean) -> Unit,
    onOpenCreateAthlete: () -> Unit,
    onOpenCompareAthletes: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenRelays: () -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenCssConverter: () -> Unit,
    onOpenTeamShare: () -> Unit,
    onOpenAthleteDetails: (String) -> Unit,
    onOpenCalendarDate: (String) -> Unit
) {
    val prefs by AppPreferencesStore.prefs.collectAsState()
    val user = uiState.user
    val athletes = uiState.athletes
    val groups = uiState.groups

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Bom dia"
            in 12..18 -> "Boa tarde"
            else -> "Boa noite"
        }
    }
    val todayLabel = remember {
        SimpleDateFormat("EEEE, d MMM", Locale.forLanguageTag("pt-PT"))
            .format(Date())
            .replaceFirstChar { it.uppercase() }
    }
    val todayDow = remember { Calendar.getInstance().get(Calendar.DAY_OF_WEEK) }
    val todayGroups = remember(groups, todayDow) {
        groups.filter { g -> g.schedule.any { matchesScheduleDay(it.day, todayDow) } }
    }

    val weekActivity = remember(athletes) { computeCurrentWeekActivity(athletes) }
    val fourWeekTrend = remember(athletes) { computeFourWeekTrend(athletes) }
    val recentPbs = remember(athletes) { computeRecentPersonalBests(athletes, limit = 6) }
    val styleCounts = remember(athletes) {
        val map = mutableMapOf<String, Int>()
        athletes.forEach { a ->
            a.trainingHistory.forEach { h ->
                if (h.style.isNotBlank()) map[h.style] = (map[h.style] ?: 0) + 1
            }
        }
        map.entries.sortedByDescending { it.value }.take(5)
    }

    val thisWeekMeters = weekActivity.sumOf { it.totalMeters }
    val prevWeekMeters = fourWeekTrend.getOrNull(2)?.totalMeters ?: 0
    val thisWeekDays = weekActivity.count { it.repCount > 0 }

    val lastTrainingInfo = remember(athletes) {
        val all = athletes.flatMap { a -> a.trainingHistory.map { a.name to it } }
        val byDate = all.groupBy { it.second.date.trim() }
        val latestDate = byDate.keys.maxByOrNull { parseDateDdMmYyyyToMillis(it) ?: 0L } ?: return@remember null
        val items = byDate[latestDate].orEmpty()
        val meters = items.sumOf { parseDistanceMeters(it.second.distance) ?: 0 }
        val blocks = items.groupBy { "${it.second.style}|${it.second.distance}" }.size
        Triple(latestDate, meters, items.size to blocks)
    }

    // For Athlete accounts: personal spotlight
    val selfAthlete = remember(athletes, user, isCoach) {
        if (!isCoach) athletes.firstOrNull { it.id == user?.id } ?: athletes.firstOrNull() else null
    }
    val selfAqua = remember(selfAthlete, prefs.defaultPoolMeters) {
        selfAthlete?.let {
            val c = if (prefs.defaultPoolMeters == 50) PoolCourse.LCM_50 else PoolCourse.SCM_25
            AquaPointsCalculator.bestAquaScoreForAthlete(it, c)
        }
    }

    var chartModeWeek by remember { mutableStateOf(true) }

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(SplashTheme.colors.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── Olympic Blue Hero Banner Header ──────────────────────────────
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(SplashTheme.colors.brandDeep, SplashTheme.colors.brandPrimary, SplashTheme.colors.brandAccent)
                            )
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onOpenProfile)
                            ) {
                                SplashAvatar(
                                    name = user?.name.orEmpty(),
                                    photoBase64 = user?.photoBase64,
                                    size = 48.dp,
                                    accentColor = Color.White
                                )
                                Column {
                                    Text(
                                        text = todayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = "$greeting, ${user?.name?.substringBefore(" ")?.ifBlank { if (isCoach) "Treinador" else "Atleta" } ?: "Treinador"}",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row {
                                IconButton(onClick = onOpenPaceCalculator) {
                                    Icon(Icons.Default.Calculate, contentDescription = "Ritmo", tint = Color.White)
                                }
                                IconButton(onClick = {
                                    val next = when (prefs.themeMode) {
                                        AppThemeMode.LIGHT -> AppThemeMode.DARK
                                        AppThemeMode.DARK -> AppThemeMode.POOLSIDE
                                        AppThemeMode.POOLSIDE -> AppThemeMode.LIGHT
                                    }
                                    AppPreferencesStore.update { it.copy(themeMode = next) }
                                }) {
                                    val icon = when (prefs.themeMode) {
                                        AppThemeMode.LIGHT -> Icons.Default.DarkMode
                                        AppThemeMode.DARK -> Icons.Default.WbSunny
                                        AppThemeMode.POOLSIDE -> Icons.Default.LightMode
                                    }
                                    Icon(icon, contentDescription = "Tema", tint = Color.White)
                                }
                            }
                        }

                        // Compact Hero Stats Row inside blue card
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            if (isCoach) {
                                HeroStat("${athletes.size}", "Atletas") { onOpenAthletes(false) }
                                HeroStat("${groups.size}", "Grupos") { onOpenAthletes(true) }
                            } else {
                                HeroStat(selfAqua?.let { "${it.first}" } ?: "—", "Pts AQUA") { selfAthlete?.let { onOpenAthleteDetails(it.id) } }
                                HeroStat("${selfAthlete?.goals?.size ?: 0}", "Objetivos") { selfAthlete?.let { onOpenAthleteDetails(it.id) } }
                            }
                            HeroStat("$thisWeekDays d", "Semana") { onOpenCalendarDate(formatCalendarDdMmYyyy(Calendar.getInstance())) }
                            HeroStat("${thisWeekMeters}m", "Volume") { chartModeWeek = !chartModeWeek }
                        }
                    }
                }
            }

            // ── Pro Aquatic Hub (2x2 Flagship Tools Grid!) ───────────────────
            item {
                SplashSectionHeader("Centro Técnico V2")
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProToolTile(
                        title = "Rankings AQUA",
                        subtitle = "Pódio & pontos FINA",
                        icon = Icons.Default.EmojiEvents,
                        accent = SplashTheme.colors.pbGold,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenLeaderboard
                    )
                    ProToolTile(
                        title = "Estafetas",
                        subtitle = "Formação ótima 4×",
                        icon = Icons.Default.Diversity3,
                        accent = SplashTheme.colors.brandPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenRelays
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProToolTile(
                        title = "Planos de Treino",
                        subtitle = "Séries → Cronómetro",
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        accent = SplashTheme.colors.aquatic,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenWorkouts
                    )
                    ProToolTile(
                        title = "CSS & 25m/50m",
                        subtitle = "5 zonas + conversor",
                        icon = Icons.Default.Speed,
                        accent = SplashTheme.colors.success,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenCssConverter
                    )
                }
            }

            // ── Secondary Quick Strip ────────────────────────────────────────
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        QuickActionPill("Cronometrar", Icons.Default.Timer, SplashTheme.colors.brandPrimary) { onOpenTimer(null) }
                    }
                    if (isCoach) {
                        item {
                            QuickActionPill("Novo Atleta", Icons.Default.PersonAdd, SplashTheme.colors.aquatic) { onOpenCreateAthlete() }
                        }
                        item {
                            QuickActionPill("Comparar 2", Icons.AutoMirrored.Filled.CompareArrows, SplashTheme.colors.warning) { onOpenCompareAthletes() }
                        }
                        item {
                            QuickActionPill("Link Equipa", Icons.Default.Public, SplashTheme.colors.success) { onOpenTeamShare() }
                        }
                    }
                    item {
                        QuickActionPill("Parciais", Icons.Default.Calculate, SplashTheme.colors.pbGold) { onOpenPaceCalculator() }
                    }
                }
            }

            // ── Athlete Personal Goals Spotlight (Athlete accounts) ──────────
            if (selfAthlete != null && selfAthlete.goals.isNotEmpty()) {
                item {
                    SplashCard(onClick = { onOpenAthleteDetails(selfAthlete.id) }) {
                        Text("OS MEUS OBJETIVOS", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
                        Spacer(Modifier.height(8.dp))
                        selfAthlete.goals.take(3).forEach { goal ->
                            val st = goal["style"].orEmpty()
                            val dist = goal["distance"].orEmpty()
                            val t = goal["time"].orEmpty()
                            val m = parseDistanceMeters(dist)
                            val prog = computeGoalProgress(
                                parseSwimTimeMillis(t) ?: 0L,
                                if (m != null) selfAthlete.personalBestMillis(st, m) else null
                            )
                            Column(modifier = Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("$dist ${strokeLabelPt(st)} ($t)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(prog.statusLabelPt, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (prog.achieved) SplashTheme.colors.success else SplashTheme.colors.brandPrimary)
                                }
                                LinearProgressIndicator(
                                    progress = { prog.progressFraction },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = if (prog.achieved) SplashTheme.colors.success else SplashTheme.colors.brandPrimary,
                                    trackColor = SplashTheme.colors.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // ── Today's Schedule (Actionable!) ───────────────────────────────
            if (todayGroups.isNotEmpty()) {
                item {
                    SplashCard(borderColor = SplashTheme.colors.brandPrimary) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = SplashTheme.colors.brandPrimary, modifier = Modifier.size(18.dp))
                            Text("TREINOS AGENDADOS HOJE", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
                        }
                        Spacer(Modifier.height(10.dp))
                        todayGroups.forEach { group ->
                            val slots = group.schedule.filter { matchesScheduleDay(it.day, todayDow) }.joinToString(" · ") { it.time }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SplashTheme.colors.surfaceVariant)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(group.name, fontWeight = FontWeight.Black, color = SplashTheme.colors.textPrimary, fontSize = 15.sp)
                                    Text("$slots · ${group.athleteIds.size} atletas", color = SplashTheme.colors.textSecondary, fontSize = 12.sp)
                                }
                                if (isCoach) {
                                    Button(
                                        onClick = { onOpenTimer(group.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SplashTheme.colors.brandPrimary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cronometrar", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Onboarding when empty ────────────────────────────────────────
            if (athletes.isEmpty() && isCoach) {
                item {
                    SplashEmptyState(
                        icon = Icons.Default.Pool,
                        title = "Começa a tua equipa no SplashControll V2",
                        subtitle = "Adiciona o primeiro atleta em 5 segundos ou abre o cronómetro multi-pista à beira da piscina.",
                        actionLabel = "Adicionar primeiro atleta",
                        onAction = onOpenCreateAthlete
                    )
                }
            }

            // ── Activity Bar Chart (Real Current Week / 4-Week Toggle) ───────
            if (athletes.any { it.trainingHistory.isNotEmpty() }) {
                item {
                    val deltaText = if (prevWeekMeters > 0) {
                        val pct = (((thisWeekMeters - prevWeekMeters).toDouble() / prevWeekMeters) * 100).toInt()
                        if (pct >= 0) "+$pct% vs sem. ant." else "$pct% vs sem. ant."
                    } else null
                    SplashCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("ATIVIDADE DE TREINO", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.textMuted)
                                Text(
                                    if (chartModeWeek) "Volume real desta semana" else "Tendência das últimas 4 semanas",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SplashTheme.colors.textPrimary
                                )
                                if (deltaText != null) {
                                    Text(
                                        deltaText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (deltaText.startsWith("+")) SplashTheme.colors.success else SplashTheme.colors.error
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(selected = chartModeWeek, onClick = { chartModeWeek = true }, label = { Text("7D", fontSize = 11.sp) })
                                FilterChip(selected = !chartModeWeek, onClick = { chartModeWeek = false }, label = { Text("4S", fontSize = 11.sp) })
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (chartModeWeek) {
                            val maxM = (weekActivity.maxOfOrNull { it.totalMeters } ?: 0).coerceAtLeast(100)
                            Row(
                                modifier = Modifier.fillMaxWidth().height(128.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                weekActivity.forEach { bucket ->
                                    val ratio = (bucket.totalMeters.toFloat() / maxM.toFloat()).coerceIn(0f, 1f)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onOpenCalendarDate(bucket.dateKey) }
                                            .padding(horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        if (bucket.totalMeters > 0) {
                                            TabularTimeText(
                                                text = if (bucket.totalMeters >= 1000) String.format(Locale.US, "%.1fk", bucket.totalMeters / 1000f) else "${bucket.totalMeters}",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = SplashTheme.colors.textMuted
                                            )
                                            Spacer(Modifier.height(3.dp))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.58f)
                                                .height((ratio * 78f).coerceAtLeast(if (bucket.totalMeters > 0) 8f else 4f).dp)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(
                                                    when {
                                                        bucket.isToday -> SplashTheme.colors.brandPrimary
                                                        bucket.totalMeters > 0 -> SplashTheme.colors.brandAccent
                                                        else -> SplashTheme.colors.surfaceVariant
                                                    }
                                                )
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = bucket.dayShortPt,
                                            fontSize = 11.sp,
                                            fontWeight = if (bucket.isToday) FontWeight.Black else FontWeight.Medium,
                                            color = if (bucket.isToday) SplashTheme.colors.brandPrimary else SplashTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            val maxM = (fourWeekTrend.maxOfOrNull { it.totalMeters } ?: 0).coerceAtLeast(100)
                            Row(
                                modifier = Modifier.fillMaxWidth().height(128.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                fourWeekTrend.forEachIndexed { idx, bucket ->
                                    val ratio = (bucket.totalMeters.toFloat() / maxM.toFloat()).coerceIn(0f, 1f)
                                    val isCurrent = idx == 3
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        TabularTimeText("${bucket.totalMeters}m", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textMuted)
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.45f)
                                                .height((ratio * 78f).coerceAtLeast(6f).dp)
                                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                                .background(if (isCurrent) SplashTheme.colors.brandPrimary else SplashTheme.colors.brandAccent.copy(alpha = 0.65f))
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(bucket.label, fontSize = 12.sp, fontWeight = if (isCurrent) FontWeight.Black else FontWeight.SemiBold, color = if (isCurrent) SplashTheme.colors.brandPrimary else SplashTheme.colors.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Last Training Card ───────────────────────────────────────────
            if (lastTrainingInfo != null) {
                val (dateStr, totalM, counts) = lastTrainingInfo
                item {
                    SplashCard(onClick = { onOpenCalendarDate(dateStr) }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("ÚLTIMO TREINO REGISTADO", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.brandPrimary)
                                Text(dateStr, style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                                Text("${totalM}m · ${counts.first} registos · ${counts.second} séries", style = MaterialTheme.typography.bodyMedium, color = SplashTheme.colors.textSecondary)
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SplashTheme.colors.textMuted)
                        }
                    }
                }
            }

            // ── Recent Personal Bests Spotlight ──────────────────────────────
            if (recentPbs.isNotEmpty()) {
                item { SplashSectionHeader("Recordes recentes", actionText = "Rankings", onAction = onOpenLeaderboard) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recentPbs) { pb ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = SplashTheme.colors.surface,
                                border = androidx.compose.foundation.BorderStroke(1.dp, SplashTheme.colors.border),
                                modifier = Modifier
                                    .width(188.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenAthleteDetails(pb.athleteId) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SplashAvatar(pb.athleteName, pb.photoBase64, size = 32.dp, accentColor = strokeColor(pb.style))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pb.athleteName, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = SplashTheme.colors.textPrimary)
                                            Text(pb.date, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                        Column {
                                            Text("${pb.meters}m ${strokeLabelPt(pb.style)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = strokeColor(pb.style))
                                            Text(if (pb.isRace) "Prova" else "Treino", fontSize = 10.sp, color = if (pb.isRace) SplashTheme.colors.pbGold else SplashTheme.colors.textMuted)
                                        }
                                        TabularTimeText(pb.timeText, fontSize = 17.sp, color = SplashTheme.colors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Style Distribution Donut ─────────────────────────────────────
            if (styleCounts.isNotEmpty()) {
                item {
                    val total = styleCounts.sumOf { it.value }.coerceAtLeast(1)
                    SplashCard {
                        Text("DISTRIBUIÇÃO POR ESTILO", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.textMuted)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Canvas(modifier = Modifier.size(96.dp)) {
                                var startAngle = -90f
                                val strokePx = 14.dp.toPx()
                                val inset = strokePx / 2f
                                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                                styleCounts.forEach { (style, count) ->
                                    val sweep = (count.toFloat() / total.toFloat()) * 360f
                                    drawArc(
                                        color = strokeColor(style),
                                        startAngle = startAngle,
                                        sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                    )
                                    startAngle += sweep
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                styleCounts.forEach { (style, count) ->
                                    val pct = (count * 100) / total
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(Modifier.size(10.dp).clip(CircleShape).background(strokeColor(style)))
                                            Text(strokeLabelPt(style), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SplashTheme.colors.textPrimary)
                                        }
                                        TabularTimeText("$pct%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textSecondary)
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

@Composable
private fun HeroStat(value: String, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        TabularTimeText(value, fontSize = 16.sp, color = Color.White)
        Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.82f), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    SplashCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = SplashTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 11.sp, color = SplashTheme.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickActionPill(label: String, icon: ImageVector, accent: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = SplashTheme.colors.textPrimary)
        }
    }
}
