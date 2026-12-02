package com.splashcontroll.v2.data

import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class SplitTarget(
    val cumulativeMeters: Int,
    val cumulativeMillis: Long,
    val lapMillis: Long
)

data class GoalProgress(
    val goalMillis: Long,
    val currentBestMillis: Long?,
    val achieved: Boolean,
    val deltaMillis: Long?, // negative = faster than goal, positive = slower (remaining to drop)
    val progressFraction: Float, // 0f..1f
    val statusLabelPt: String
)

data class AthleteComparisonRow(
    val style: String,
    val meters: Int,
    val timeAMillis: Long?,
    val timeBMillis: Long?,
    val deltaMillis: Long? // A - B: negative means A is faster
)

data class DayVolumeBucket(
    val dayShortPt: String, // Seg, Ter, ...
    val dateKey: String,    // dd/MM/yyyy
    val totalMeters: Int,
    val repCount: Int,
    val isToday: Boolean
)

data class FourWeekBucket(
    val label: String,
    val totalMeters: Int,
    val sessionDays: Int
)

data class ProgressionPoint(
    val dateLabel: String,
    val sortKey: Long,
    val timeMillis: Long,
    val isRace: Boolean,
    val title: String
)

data class RecentPbSpotlight(
    val athleteId: String,
    val athleteName: String,
    val photoBase64: String,
    val style: String,
    val meters: Int,
    val timeText: String,
    val date: String,
    val isRace: Boolean
)

fun formatMillisToSwimTime(millis: Long): String {
    val clamped = millis.coerceAtLeast(0L)
    val totalCentis = (clamped / 10L)
    val centis = totalCentis % 100
    val totalSeconds = totalCentis / 100
    val seconds = totalSeconds % 60
    val minutes = totalSeconds / 60
    return if (minutes > 0) {
        String.format(Locale.US, "%d:%02d.%02d", minutes, seconds, centis)
    } else {
        String.format(Locale.US, "%02d.%02d", seconds, centis)
    }
}

fun formatMillisCompactDelta(deltaMillis: Long): String {
    val sign = if (deltaMillis <= 0L) "−" else "+"
    val absMs = abs(deltaMillis)
    val seconds = absMs / 1000.0
    return if (seconds >= 60.0) {
        "$sign${formatMillisToSwimTime(absMs)}"
    } else {
        String.format(Locale.US, "%s%.2fs", sign, seconds)
    }
}

fun computePacePer100mMillis(timeMillis: Long, distanceMeters: Int): Long? {
    if (timeMillis <= 0L || distanceMeters <= 0) return null
    return ((timeMillis.toDouble() / distanceMeters.toDouble()) * 100.0).roundToLong()
}

fun formatPacePer100m(timeMillis: Long, distanceMeters: Int): String? {
    val paceMs = computePacePer100mMillis(timeMillis, distanceMeters) ?: return null
    return "${formatMillisToSwimTime(paceMs)} /100m"
}

fun formatPacePer100m(timeText: String, distanceText: String): String? {
    val ms = parseSwimTimeMillis(timeText) ?: return null
    val meters = parseDistanceMeters(distanceText) ?: return null
    return formatPacePer100m(ms, meters)
}

fun parseDistanceMeters(raw: String): Int? =
    raw.trim().lowercase(Locale.ROOT).removeSuffix("m").trim().toIntOrNull()?.takeIf { it > 0 }

/**
 * Generates even-pace split targets for a given target time, total distance, and pool length (25m or 50m).
 */
fun calculateTargetSplits(targetMillis: Long, distanceMeters: Int, poolMeters: Int): List<SplitTarget> {
    if (targetMillis <= 0L || distanceMeters <= 0 || poolMeters <= 0) return emptyList()
    val step = if (distanceMeters < poolMeters) distanceMeters else poolMeters
    val splits = mutableListOf<SplitTarget>()
    var prevCumulative = 0L
    var currentMeters = step
    while (currentMeters <= distanceMeters) {
        val cumMs = ((targetMillis.toDouble() * currentMeters.toDouble()) / distanceMeters.toDouble()).roundToLong()
        splits += SplitTarget(
            cumulativeMeters = currentMeters,
            cumulativeMillis = cumMs,
            lapMillis = (cumMs - prevCumulative).coerceAtLeast(0L)
        )
        prevCumulative = cumMs
        currentMeters += step
    }
    if (splits.lastOrNull()?.cumulativeMeters != distanceMeters) {
        splits += SplitTarget(
            cumulativeMeters = distanceMeters,
            cumulativeMillis = targetMillis,
            lapMillis = (targetMillis - prevCumulative).coerceAtLeast(0L)
        )
    }
    return splits
}

fun computeGoalProgress(goalTimeMillis: Long, currentBestMillis: Long?): GoalProgress {
    if (goalTimeMillis <= 0L) {
        return GoalProgress(0L, currentBestMillis, false, null, 0f, "Tempo inválido")
    }
    if (currentBestMillis == null || currentBestMillis <= 0L) {
        return GoalProgress(goalTimeMillis, null, false, null, 0f, "Sem registo nesta prova")
    }
    val delta = currentBestMillis - goalTimeMillis
    val achieved = currentBestMillis <= goalTimeMillis
    val fraction = if (achieved) {
        1f
    } else {
        // 100% at goal, scales smoothly down as gap reaches +25% slower than goal
        val ratio = (goalTimeMillis.toDouble() / currentBestMillis.toDouble()).toFloat()
        ((ratio - 0.75f) / 0.25f).coerceIn(0.08f, 0.99f)
    }
    val label = if (achieved) {
        if (delta == 0L) "Objetivo atingido!" else "Atingido (${formatMillisCompactDelta(delta)})"
    } else {
        "Faltam ${formatMillisCompactDelta(delta).removePrefix("+")}"
    }
    return GoalProgress(
        goalMillis = goalTimeMillis,
        currentBestMillis = currentBestMillis,
        achieved = achieved,
        deltaMillis = delta,
        progressFraction = fraction,
        statusLabelPt = label
    )
}

fun computeAthleteComparison(
    athleteA: AuthRepository.AthleteProfile,
    athleteB: AuthRepository.AthleteProfile
): List<AthleteComparisonRow> {
    val rows = mutableListOf<AthleteComparisonRow>()
    for (style in recordStyles) {
        val distances = (recordDistances(style, race = true) + recordDistances(style, race = false))
            .distinct()
            .sorted()
        for (meters in distances) {
            val bestA = athleteA.personalBestMillis(style, meters)
            val bestB = athleteB.personalBestMillis(style, meters)
            if (bestA != null || bestB != null) {
                val delta = if (bestA != null && bestB != null) bestA - bestB else null
                rows += AthleteComparisonRow(style, meters, bestA, bestB, delta)
            }
        }
    }
    return rows
}

fun parseDateDdMmYyyyToMillis(dateStr: String): Long? {
    val clean = dateStr.trim()
    val parts = clean.split("/")
    if (parts.size != 3) return null
    val d = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val y = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31 || y < 1950 || y > 2100) return null
    val cal = Calendar.getInstance().apply {
        isLenient = false
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, m - 1)
        set(Calendar.DAY_OF_MONTH, d)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return runCatching { cal.timeInMillis }.getOrNull()
}

fun formatCalendarDdMmYyyy(cal: Calendar): String =
    String.format(
        Locale.US,
        "%02d/%02d/%04d",
        cal.get(Calendar.DAY_OF_MONTH),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.YEAR)
    )

/**
 * Computes real current-week (Mon..Sun) activity buckets for the week containing [nowMillis].
 */
fun computeCurrentWeekActivity(
    athletes: List<AuthRepository.AthleteProfile>,
    nowMillis: Long = System.currentTimeMillis()
): List<DayVolumeBucket> {
    val todayCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayKey = formatCalendarDdMmYyyy(todayCal)

    val mondayCal = (todayCal.clone() as Calendar).apply {
        val dow = get(Calendar.DAY_OF_WEEK)
        val daysSinceMonday = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        add(Calendar.DAY_OF_MONTH, -daysSinceMonday)
    }

    val labels = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
    val metersByDate = mutableMapOf<String, Int>()
    val repsByDate = mutableMapOf<String, Int>()

    for (athlete in athletes) {
        for (entry in athlete.trainingHistory) {
            val key = entry.date.trim()
            if (key.isEmpty()) continue
            val m = parseDistanceMeters(entry.distance) ?: 0
            metersByDate[key] = (metersByDate[key] ?: 0) + m
            repsByDate[key] = (repsByDate[key] ?: 0) + 1
        }
    }

    return labels.mapIndexed { idx, label ->
        val c = (mondayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, idx) }
        val key = formatCalendarDdMmYyyy(c)
        DayVolumeBucket(
            dayShortPt = label,
            dateKey = key,
            totalMeters = metersByDate[key] ?: 0,
            repCount = repsByDate[key] ?: 0,
            isToday = key == todayKey
        )
    }
}

fun computeFourWeekTrend(
    athletes: List<AuthRepository.AthleteProfile>,
    nowMillis: Long = System.currentTimeMillis()
): List<FourWeekBucket> {
    val todayCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val thisMonday = (todayCal.clone() as Calendar).apply {
        val dow = get(Calendar.DAY_OF_WEEK)
        val daysSinceMonday = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
        add(Calendar.DAY_OF_MONTH, -daysSinceMonday)
    }
    val labels = listOf("-3S", "-2S", "-1S", "Esta")
    val bucketsMeters = IntArray(4)
    val bucketsDays = Array(4) { mutableSetOf<String>() }

    val weekStarts = (0..3).map { i ->
        (thisMonday.clone() as Calendar).apply { add(Calendar.WEEK_OF_YEAR, -(3 - i)) }.timeInMillis
    }
    val endOfThisWeek = (thisMonday.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 7) }.timeInMillis

    for (athlete in athletes) {
        for (entry in athlete.trainingHistory) {
            val ms = parseDateDdMmYyyyToMillis(entry.date) ?: continue
            if (ms < weekStarts[0] || ms >= endOfThisWeek) continue
            val idx = weekStarts.indexOfLast { ms >= it }
            if (idx in 0..3) {
                bucketsMeters[idx] += parseDistanceMeters(entry.distance) ?: 0
                bucketsDays[idx].add(entry.date.trim())
            }
        }
    }

    return labels.mapIndexed { i, label ->
        FourWeekBucket(label = label, totalMeters = bucketsMeters[i], sessionDays = bucketsDays[i].size)
    }
}

/**
 * Extracts chronological progression points for an athlete on a specific (style, meters) pair,
 * combining both trainingHistory entries and race entries.
 */
fun computeProgressionPoints(
    athlete: AuthRepository.AthleteProfile,
    style: String,
    meters: Int
): List<ProgressionPoint> {
    val points = mutableListOf<ProgressionPoint>()
    athlete.trainingHistory.forEach { h ->
        if (h.style.equals(style, ignoreCase = true) && parseDistanceMeters(h.distance) == meters) {
            val ms = parseSwimTimeMillis(h.time)
            val dateMs = parseDateDdMmYyyyToMillis(h.date)
            if (ms != null && ms > 0L && dateMs != null) {
                points += ProgressionPoint(h.date.trim(), dateMs, ms, isRace = false, title = h.title)
            }
        }
    }
    athlete.recordEntries(style, race = true).forEach { r ->
        if (r.distanceMeters() == meters) {
            val ms = parseSwimTimeMillis(r.time)
            val dateMs = parseDateDdMmYyyyToMillis(r.date)
            if (ms != null && ms > 0L && dateMs != null) {
                points += ProgressionPoint(r.date.trim(), dateMs, ms, isRace = true, title = r.title)
            }
        }
    }
    // Keep best time per date to avoid cluttered vertical stacks on the chart
    return points
        .groupBy { it.dateLabel }
        .values
        .map { sameDay -> sameDay.minBy { it.timeMillis } }
        .sortedBy { it.sortKey }
}

fun computeRecentPersonalBests(
    athletes: List<AuthRepository.AthleteProfile>,
    limit: Int = 6
): List<RecentPbSpotlight> {
    data class Candidate(val item: RecentPbSpotlight, val sortKey: Long)
    val list = mutableListOf<Candidate>()
    for (athlete in athletes) {
        for (style in recordStyles) {
            for (isRace in listOf(true, false)) {
                val bests = bestRecords(athlete.recordEntries(style, race = isRace), style, race = isRace)
                for ((meters, entry) in bests) {
                    val sortKey = parseDateDdMmYyyyToMillis(entry.date) ?: continue
                    list += Candidate(
                        item = RecentPbSpotlight(
                            athleteId = athlete.id,
                            athleteName = athlete.name,
                            photoBase64 = athlete.photoBase64,
                            style = style,
                            meters = meters,
                            timeText = entry.time,
                            date = entry.date,
                            isRace = isRace
                        ),
                        sortKey = sortKey
                    )
                }
            }
        }
    }
    return list.sortedByDescending { it.sortKey }.take(limit).map { it.item }
}

fun normalizeSearchText(text: String): String {
    val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").trim()
}

fun dayOfWeekNamePt(calendarDayOfWeek: Int): String = when (calendarDayOfWeek) {
    Calendar.MONDAY -> "Segunda-feira"
    Calendar.TUESDAY -> "Terça-feira"
    Calendar.WEDNESDAY -> "Quarta-feira"
    Calendar.THURSDAY -> "Quinta-feira"
    Calendar.FRIDAY -> "Sexta-feira"
    Calendar.SATURDAY -> "Sábado"
    Calendar.SUNDAY -> "Domingo"
    else -> ""
}

fun matchesScheduleDay(scheduleDay: String, calendarDayOfWeek: Int): Boolean {
    val norm = normalizeSearchText(scheduleDay)
    return when (calendarDayOfWeek) {
        Calendar.MONDAY -> norm.startsWith("seg") || norm.startsWith("mon")
        Calendar.TUESDAY -> norm.startsWith("ter") || norm.startsWith("tue")
        Calendar.WEDNESDAY -> norm.startsWith("qua") || norm.startsWith("wed")
        Calendar.THURSDAY -> norm.startsWith("qui") || norm.startsWith("thu")
        Calendar.FRIDAY -> norm.startsWith("sex") || norm.startsWith("fri")
        Calendar.SATURDAY -> norm.startsWith("sab") || norm.startsWith("sat")
        Calendar.SUNDAY -> norm.startsWith("dom") || norm.startsWith("sun")
        else -> false
    }
}
