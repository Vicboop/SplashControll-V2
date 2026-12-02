package com.splashcontroll.v2.data

internal val recordStyles = listOf("Freestyle", "Backstroke", "Breaststroke", "Butterfly", "Medley", "Open Water")
internal fun recordDistances(style: String, race: Boolean): List<Int> = when (style) {
    "Open Water" -> if (race) listOf(750, 1500, 1900, 3200, 5000) else emptyList()
    "Medley" -> listOf(100, 200, 400)
    else -> if (style in recordStyles) listOf(25, 50, 100, 200, 400) else emptyList()
}
internal fun bestRecords(entries: List<AuthRepository.PerformanceEntry>, style: String, race: Boolean): List<Pair<Int, AuthRepository.PerformanceEntry>> =
    entries.mapNotNull { entry ->
        val meters = entry.distance.trim().lowercase().removeSuffix("m").trim().toIntOrNull()
        val time = parseSwimTimeMillis(entry.time)
        if (meters in recordDistances(style, race) && time != null && time > 0) meters!! to entry else null
    }.groupBy { it.first }.map { (meters, times) -> meters to times.minBy { parseSwimTimeMillis(it.second.time)!! }.second }.sortedBy { it.first }

internal fun AuthRepository.AthleteProfile.recordEntries(style: String, race: Boolean): List<AuthRepository.PerformanceEntry> = when (style) {
    "Freestyle" -> if (race) raceFreestyle else trainingFreestyle
    "Backstroke" -> if (race) raceBackstroke else trainingBackstroke
    "Breaststroke" -> if (race) raceBreaststroke else trainingBreaststroke
    "Butterfly" -> if (race) raceButterfly else trainingButterfly
    "Medley" -> if (race) raceMedley else trainingMedley
    "Open Water" -> if (race) raceOpenWater else emptyList()
    else -> emptyList()
}

internal fun raceSeason(entry: AuthRepository.PerformanceEntry): String {
    val seasonLabel = Regex("""(?<![\d/])(\d{2})/(\d{2})(?![\d/])""").findAll(entry.title).firstOrNull {
        (it.groupValues[1].toInt() + 1) % 100 == it.groupValues[2].toInt()
    }
    if (seasonLabel != null) return seasonLabel.value
    if (entry.title.contains("XIRA 2026", ignoreCase = true)) return "25/26"
    val date = entry.date.trim()
    if (!isValidCalendarInput(date)) return "Sem época"
    val (_, month, year) = date.split('/').map(String::toInt)
    val startYear = if (month >= 9) year else year - 1
    return "%02d/%02d".format(java.util.Locale.ROOT, startYear % 100, (startYear + 1) % 100)
}

internal fun AuthRepository.AthleteProfile.raceResultsBySeason() =
    recordStyles.flatMap { style -> recordEntries(style, race = true).map { style to it } }
        .groupBy { (_, entry) -> raceSeason(entry) }
        .toList()
        .sortedByDescending { (season, _) -> season.substringBefore('/').toIntOrNull() ?: -1 }
        .map { (season, results) ->
            season to results.groupBy({ it.first }, { it.second }).mapValues { (_, entries) ->
                entries.sortedBy { it.distance.filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE }
            }
        }

internal fun AuthRepository.AthleteProfile.hasRaceResult(style: String): Boolean =
    recordEntries(style, race = true).any { (parseSwimTimeMillis(it.time) ?: 0L) > 0L }

internal fun AuthRepository.AthleteProfile.swimEntries(style: String) =
    recordEntries(style, race = true) + recordEntries(style, race = false)

internal fun AuthRepository.AthleteProfile.personalBestMillis(style: String, meters: Int): Long? =
    bestSwimMillis(swimEntries(style), meters)

internal fun bestSwimEntry(entries: List<AuthRepository.PerformanceEntry>, meters: Int): AuthRepository.PerformanceEntry? =
    entries.asSequence()
        .filter { it.distanceMeters() == meters }
        .mapNotNull { entry -> parseSwimTimeMillis(entry.time)?.takeIf { it > 0L }?.let { entry to it } }
        .minByOrNull { it.second }?.first

internal fun bestSwimMillis(entries: List<AuthRepository.PerformanceEntry>, meters: Int): Long? =
    bestSwimEntry(entries, meters)?.let { parseSwimTimeMillis(it.time) }

internal fun AuthRepository.PerformanceEntry.distanceMeters(): Int? =
    distance.trim().lowercase().removeSuffix("m").trim().toIntOrNull()?.takeIf { it > 0 }

