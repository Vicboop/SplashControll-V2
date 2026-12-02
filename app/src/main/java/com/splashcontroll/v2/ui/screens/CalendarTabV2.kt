package com.splashcontroll.v2.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.components.SplashCard
import com.splashcontroll.v2.ui.components.TabularTimeText
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.strokeColor
import com.splashcontroll.v2.ui.theme.strokeLabelPt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class CalendarDayCell(
    val dayOfMonth: Int,
    val dateKey: String,
    val dayOfWeek: Int,
    val isToday: Boolean,
    val hasTraining: Boolean,
    val hasRace: Boolean,
    val hasScheduledGroup: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarTabV2(
    uiState: SplashUiState,
    isCoach: Boolean,
    focusedDate: String?,
    onConsumeFocusedDate: () -> Unit,
    onStartTimerForGroup: (String) -> Unit
) {
    val todayCal = remember { Calendar.getInstance() }
    val todayKey = remember { formatCalendarDdMmYyyy(todayCal) }

    var displayedYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) } // 0-based
    var selectedDateKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(focusedDate) {
        if (!focusedDate.isNullOrBlank()) {
            val parts = focusedDate.split("/")
            if (parts.size == 3) {
                val m = parts[1].toIntOrNull()
                val y = parts[2].toIntOrNull()
                if (m != null && y != null && m in 1..12) {
                    displayedMonth = m - 1
                    displayedYear = y
                }
            }
            selectedDateKey = focusedDate
            onConsumeFocusedDate()
        }
    }

    val trainingsByDate = remember(uiState.athletes) {
        uiState.athletes.flatMap { a -> a.trainingHistory.map { a.name to it } }
            .groupBy { it.second.date.trim() }
    }
    val racesByDate = remember(uiState.athletes) {
        uiState.athletes.flatMap { a ->
            recordStyles.flatMap { style ->
                a.recordEntries(style, race = true).map { Triple(a.name, style, it) }
            }
        }.groupBy { it.third.date.trim() }
    }

    val monthTitle = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply { set(displayedYear, displayedMonth, 1) }
        SimpleDateFormat("MMMM yyyy", Locale.forLanguageTag("pt-PT"))
            .format(cal.time)
            .replaceFirstChar { it.uppercase() }
    }

    val monthCells = remember(displayedYear, displayedMonth, trainingsByDate, racesByDate, uiState.groups) {
        val cal = Calendar.getInstance().apply { set(displayedYear, displayedMonth, 1) }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val leadingBlanks = if (firstDow == Calendar.SUNDAY) 6 else firstDow - Calendar.MONDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val cells = mutableListOf<CalendarDayCell?>()
        repeat(leadingBlanks) { cells += null }
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            val key = formatCalendarDdMmYyyy(cal)
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val scheduled = uiState.groups.any { g -> g.schedule.any { matchesScheduleDay(it.day, dow) } }
            cells += CalendarDayCell(
                dayOfMonth = day,
                dateKey = key,
                dayOfWeek = dow,
                isToday = key == todayKey,
                hasTraining = trainingsByDate.containsKey(key),
                hasRace = racesByDate.containsKey(key),
                hasScheduledGroup = scheduled
            )
        }
        while (cells.size % 7 != 0) cells += null
        cells
    }

    val monthStats = remember(monthCells, trainingsByDate) {
        var meters = 0
        var reps = 0
        var activeDays = 0
        monthCells.filterNotNull().forEach { cell ->
            val list = trainingsByDate[cell.dateKey]
            if (!list.isNullOrEmpty()) {
                activeDays++
                reps += list.size
                meters += list.sumOf { parseDistanceMeters(it.second.distance) ?: 0 }
            }
        }
        Triple(meters, activeDays, reps)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SplashTheme.colors.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("CALENDÁRIO", style = MaterialTheme.typography.labelMedium, color = SplashTheme.colors.brandPrimary)
                    Text("Treinos & Provas", style = MaterialTheme.typography.headlineMedium, color = SplashTheme.colors.textPrimary)
                }
                FilledTonalButton(
                    onClick = {
                        displayedYear = todayCal.get(Calendar.YEAR)
                        displayedMonth = todayCal.get(Calendar.MONTH)
                        selectedDateKey = todayKey
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Today, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Hoje", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Monthly Summary Bar
        item {
            SplashCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MonthKpi("${monthStats.first}m", "Volume do mês", SplashTheme.colors.brandPrimary)
                    MonthKpi("${monthStats.second}", "Dias ativos", SplashTheme.colors.aquatic)
                    MonthKpi("${monthStats.third}", "Registos", SplashTheme.colors.success)
                }
            }
        }

        // Calendar Grid
        item {
            SplashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (displayedMonth == 0) {
                            displayedMonth = 11; displayedYear--
                        } else displayedMonth--
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mês anterior")
                    }
                    Text(monthTitle, style = MaterialTheme.typography.titleLarge, color = SplashTheme.colors.textPrimary)
                    IconButton(onClick = {
                        if (displayedMonth == 11) {
                            displayedMonth = 0; displayedYear++
                        } else displayedMonth++
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mês seguinte")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom").forEach { d ->
                        Text(
                            text = d,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = SplashTheme.colors.textMuted
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                monthCells.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        week.forEach { cell ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        if (cell != null) {
                                            val bg = when {
                                                cell.dateKey == selectedDateKey -> SplashTheme.colors.brandPrimary
                                                cell.isToday -> SplashTheme.colors.brandPrimary.copy(alpha = 0.14f)
                                                cell.hasTraining -> SplashTheme.colors.surfaceVariant
                                                else -> Color.Transparent
                                            }
                                            Modifier
                                                .background(bg)
                                                .then(
                                                    if (cell.isToday && cell.dateKey != selectedDateKey)
                                                        Modifier.border(1.5.dp, SplashTheme.colors.brandPrimary, RoundedCornerShape(12.dp))
                                                    else Modifier
                                                )
                                                .clickable { selectedDateKey = cell.dateKey }
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (cell != null) {
                                    val isSel = cell.dateKey == selectedDateKey
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${cell.dayOfMonth}",
                                            fontSize = 13.sp,
                                            fontWeight = if (cell.isToday || isSel || cell.hasTraining) FontWeight.Black else FontWeight.Medium,
                                            color = if (isSel) Color.White else SplashTheme.colors.textPrimary
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.padding(top = 2.dp)
                                        ) {
                                            if (cell.hasTraining) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSel) Color.White else SplashTheme.colors.brandPrimary))
                                            }
                                            if (cell.hasRace) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSel) Color.Yellow else SplashTheme.colors.pbGold))
                                            }
                                            if (cell.hasScheduledGroup) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSel) Color.White.copy(alpha = 0.7f) else SplashTheme.colors.aquatic))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    LegendDot("Treino", SplashTheme.colors.brandPrimary)
                    LegendDot("Prova", SplashTheme.colors.pbGold)
                    LegendDot("Agendado", SplashTheme.colors.aquatic)
                }
            }
        }
    }

    // Selected Day Bottom Sheet
    selectedDateKey?.let { dateKey ->
        val dayTrainings = trainingsByDate[dateKey].orEmpty()
        val dayRaces = racesByDate[dateKey].orEmpty()
        val dayDow = remember(dateKey) {
            parseDateDdMmYyyyToMillis(dateKey)?.let { ms ->
                Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.DAY_OF_WEEK)
            } ?: Calendar.MONDAY
        }
        val scheduledGroups = remember(uiState.groups, dayDow) {
            uiState.groups.filter { g -> g.schedule.any { matchesScheduleDay(it.day, dayDow) } }
        }
        val totalMeters = dayTrainings.sumOf { parseDistanceMeters(it.second.distance) ?: 0 }

        ModalBottomSheet(
            onDismissRequest = { selectedDateKey = null },
            containerColor = SplashTheme.colors.surface
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        "${dayOfWeekNamePt(dayDow)} · $dateKey",
                        style = MaterialTheme.typography.titleLarge,
                        color = SplashTheme.colors.textPrimary
                    )
                    if (totalMeters > 0) {
                        Text(
                            "Volume total: ${totalMeters}m · ${dayTrainings.size} registos",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SplashTheme.colors.brandPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (dayRaces.isNotEmpty()) {
                    item {
                        Text("PROVAS", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.pbGold)
                    }
                    items(dayRaces) { (athleteName, style, entry) ->
                        SplashCard(containerColor = SplashTheme.colors.surfaceVariant, contentPadding = PaddingValues(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(athleteName, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                                    Text("${entry.distance} ${strokeLabelPt(style)}", fontSize = 12.sp, color = strokeColor(style), fontWeight = FontWeight.Bold)
                                    if (entry.title.isNotBlank()) Text(entry.title, fontSize = 11.sp, color = SplashTheme.colors.textSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    TabularTimeText(entry.time, fontSize = 16.sp, color = SplashTheme.colors.pbGold)
                                    formatPacePer100m(entry.time, entry.distance)?.let {
                                        Text(it, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                    }
                                }
                            }
                        }
                    }
                }

                if (dayTrainings.isNotEmpty()) {
                    val grouped = dayTrainings.groupBy { "${it.second.style}|${it.second.distance}" }.toList()
                    item {
                        Text("TREINOS REGISTADOS", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.brandPrimary)
                    }
                    items(grouped) { (_, entries) ->
                        val first = entries.first().second
                        SplashCard(containerColor = SplashTheme.colors.surfaceVariant, contentPadding = PaddingValues(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${entries.size}× ${first.distance} ${strokeLabelPt(first.style)}",
                                    fontWeight = FontWeight.Black,
                                    color = strokeColor(first.style)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            entries.forEach { (athleteName, entry) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(athleteName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SplashTheme.colors.textPrimary)
                                        if (entry.title.isNotBlank()) Text(entry.title, fontSize = 11.sp, color = SplashTheme.colors.textMuted)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        TabularTimeText(entry.time, fontSize = 14.sp)
                                        formatPacePer100m(entry.time, entry.distance)?.let {
                                            Text(it, fontSize = 10.sp, color = SplashTheme.colors.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (scheduledGroups.isNotEmpty()) {
                    item {
                        Text("GRUPOS AGENDADOS", style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.aquatic)
                    }
                    items(scheduledGroups) { g ->
                        val times = g.schedule.filter { matchesScheduleDay(it.day, dayDow) }.joinToString(" · ") { it.time }
                        SplashCard(containerColor = SplashTheme.colors.surfaceVariant, contentPadding = PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, fontWeight = FontWeight.Bold, color = SplashTheme.colors.textPrimary)
                                    Text("$times · ${g.athleteIds.size} atletas", fontSize = 12.sp, color = SplashTheme.colors.textSecondary)
                                }
                                if (isCoach) {
                                    FilledTonalButton(
                                        onClick = {
                                            selectedDateKey = null
                                            onStartTimerForGroup(g.id)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Cronometrar", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (dayTrainings.isEmpty() && dayRaces.isEmpty() && scheduledGroups.isEmpty()) {
                    item {
                        Text(
                            "Sem treinos registados nem grupos agendados neste dia.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SplashTheme.colors.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthKpi(value: String, label: String, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TabularTimeText(value, fontSize = 18.sp, color = accent)
        Text(label, style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textMuted)
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = SplashTheme.colors.textSecondary)
    }
}
