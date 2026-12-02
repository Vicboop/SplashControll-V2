package com.splashcontroll.v2.data

import com.splashcontroll.v2.data.AuthRepository.PerformanceEntry
import com.splashcontroll.v2.data.AuthRepository.TrainingHistoryEntry

// These codecs keep optional notes compatible with older Firestore documents.
internal fun parsePerformanceList(raw: Any?): List<PerformanceEntry> =
    (raw as? List<*>)?.filterIsInstance<Map<*, *>>()?.map { m ->
        PerformanceEntry(
            distance = m["distance"]?.toString().orEmpty(),
            time = m["time"]?.toString().orEmpty(),
            lactate = m["lactate"]?.toString().orEmpty(),
            bpmAvg = m["bpmAvg"]?.toString().orEmpty(),
            bpmMax = m["bpmMax"]?.toString().orEmpty(),
            date = m["date"]?.toString().orEmpty(),
            title = m["title"]?.toString().orEmpty(),
            comment = m["comment"]?.toString().orEmpty()
        )
    } ?: emptyList()

internal fun performanceEntryToMap(e: PerformanceEntry): Map<String, String> =
    mapOf("distance" to e.distance, "time" to e.time, "lactate" to e.lactate, "bpmAvg" to e.bpmAvg, "bpmMax" to e.bpmMax, "date" to e.date, "title" to e.title, "comment" to e.comment)

internal fun parseTrainingHistory(raw: Any?): List<TrainingHistoryEntry> =
    (raw as? List<*>)?.filterIsInstance<Map<*, *>>()?.map { m ->
        TrainingHistoryEntry(
            date = m["date"]?.toString().orEmpty(),
            style = m["style"]?.toString().orEmpty(),
            distance = m["distance"]?.toString().orEmpty(),
            time = m["time"]?.toString().orEmpty(),
            title = m["title"]?.toString().orEmpty(),
            comment = m["comment"]?.toString().orEmpty(),
            laps = (m["laps"] as? List<*>)?.filterIsInstance<String>().orEmpty()
        )
    } ?: emptyList()

internal fun trainingHistoryEntryToMap(e: TrainingHistoryEntry): Map<String, Any> =
    mapOf<String, Any>("date" to e.date, "style" to e.style, "distance" to e.distance, "time" to e.time, "title" to e.title, "comment" to e.comment) +
        (if (e.laps.isNotEmpty()) mapOf("laps" to e.laps) else emptyMap())

/** Removes only the first history entry that matches a saved timer result (same date, style, distance and time). */
internal fun removeFirstMatchingHistory(
    history: List<TrainingHistoryEntry>,
    date: String,
    style: String,
    distance: String,
    time: String
): List<TrainingHistoryEntry> {
    val index = history.indexOfFirst {
        it.date.trim() == date.trim() &&
            it.style.equals(style.trim(), ignoreCase = true) &&
            it.distance.equals(distance.trim(), ignoreCase = true) &&
            it.time.trim() == time.trim()
    }
    return if (index < 0) history else history.filterIndexed { i, _ -> i != index }
}

internal fun mergeBestTrainingEntry(entries: List<PerformanceEntry>, newEntry: PerformanceEntry): List<PerformanceEntry> {
    val newMillis = parseSwimTimeMillis(newEntry.time) ?: return entries
    var foundDistance = false
    val merged = entries.map { existing ->
        if (existing.distance.equals(newEntry.distance, ignoreCase = true)) {
            foundDistance = true
            val existingMillis = parseSwimTimeMillis(existing.time)
            if (existingMillis == null || newMillis < existingMillis) {
                existing.copy(time = newEntry.time, date = newEntry.date, title = newEntry.title, comment = newEntry.comment)
            } else {
                existing
            }
        } else {
            existing
        }
    }
    return if (foundDistance) merged else merged + newEntry
}

internal fun parseSwimTimeMillis(value: String): Long? {
    val clean = value.trim()
    if (clean.isBlank()) return null
    val parts = clean.split(":")
    if (parts.size > 2) return null
    val minutes = if (parts.size == 2) parts[0].toLongOrNull() ?: return null else 0L
    val secondPart = if (parts.size == 2) parts[1] else parts[0]
    val secondPieces = secondPart.split(".")
    if (secondPieces.size > 2) return null
    val seconds = secondPieces[0].toLongOrNull() ?: return null
    if (seconds !in 0..59) return null
    val centiseconds = secondPieces.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0L
    return minutes * 60_000L + seconds * 1000L + centiseconds * 10L
}


