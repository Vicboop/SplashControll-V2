package com.splashcontroll.v2.data

import java.util.Calendar

data class ScheduledGroupMatch(
    val group: AuthRepository.TrainingGroup,
    val slot: AuthRepository.ScheduleSlot,
    val slotKey: String // unique per group + date + slot time
)

/**
 * Parses a "HH:MM" (or "H:MM" / "18h30") schedule string into minutes since midnight.
 */
fun parseClockMinutesOfDay(raw: String): Int? {
    val clean = raw.trim().lowercase().replace('h', ':')
    val parts = clean.split(':')
    if (parts.size != 2) return null
    val h = parts[0].filter(Char::isDigit).toIntOrNull() ?: return null
    val m = parts[1].filter(Char::isDigit).toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

/**
 * Finds the group currently inside its scheduled training window
 * ([start - leadMinutes, start + durationMinutes]) for [nowCal].
 */
fun findScheduledGroupNow(
    groups: List<AuthRepository.TrainingGroup>,
    nowCal: Calendar = Calendar.getInstance(),
    leadMinutes: Int = 15,
    durationMinutes: Int = 90
): ScheduledGroupMatch? {
    val dow = nowCal.get(Calendar.DAY_OF_WEEK)
    val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
    val dateKey = formatCalendarDdMmYyyy(nowCal)

    var bestMatch: Pair<Int, ScheduledGroupMatch>? = null
    for (group in groups) {
        for (slot in group.schedule) {
            if (!matchesScheduleDay(slot.day, dow)) continue
            val startMin = parseClockMinutesOfDay(slot.time) ?: continue
            val diff = nowMin - startMin
            if (diff in -leadMinutes..durationMinutes) {
                val dist = kotlin.math.abs(diff)
                val match = ScheduledGroupMatch(
                    group = group,
                    slot = slot,
                    slotKey = "${group.id}_${dateKey}_${slot.time.trim()}"
                )
                if (bestMatch == null || dist < bestMatch.first) {
                    bestMatch = dist to match
                }
            }
        }
    }
    return bestMatch?.second
}

data class OrderedTeamImport(
    val orderedAthletes: List<AuthRepository.AthleteProfile>,
    val preselectedIds: List<String>
)

/**
 * Orders a group's athletes using the exact order from the last session with that group.
 * Athletes from [lastSessionOrder] appear first (in that exact order) and are preselected.
 * Any remaining members appear alphabetically after them.
 * If there is no prior session order, all members are preselected alphabetically.
 */
fun orderAthletesForTeamImport(
    groupMembers: List<AuthRepository.AthleteProfile>,
    lastSessionOrder: List<String>
): OrderedTeamImport {
    if (groupMembers.isEmpty()) return OrderedTeamImport(emptyList(), emptyList())
    val byId = groupMembers.associateBy { it.id }
    val validPrevious = lastSessionOrder.distinct().mapNotNull { byId[it] }
    if (validPrevious.isEmpty()) {
        val alpha = groupMembers.sortedBy { normalizeSearchText(it.name) }
        return OrderedTeamImport(orderedAthletes = alpha, preselectedIds = alpha.map { it.id })
    }
    val prevSet = validPrevious.map { it.id }.toSet()
    val others = groupMembers
        .filter { it.id !in prevSet }
        .sortedBy { normalizeSearchText(it.name) }
    return OrderedTeamImport(
        orderedAthletes = validPrevious + others,
        preselectedIds = validPrevious.map { it.id }
    )
}

/**
 * Safely moves an element from [fromIndex] to [toIndex], returning a new list
 * (or the original list if indices are invalid or identical).
 */
fun <T> moveItemInList(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}
