package com.splashcontroll.v2.data

import java.util.Locale

internal fun recordStyleLabel(style: String): String = when (style) {
    "Freestyle" -> "Livres"
    "Backstroke" -> "Costas"
    "Breaststroke" -> "Bruços"
    "Butterfly" -> "Mariposa"
    "Medley" -> "Estilos (Medley)"
    "Open Water" -> "Águas abertas"
    else -> style
}

internal fun athleteRecordsText(athlete: AuthRepository.AthleteProfile, exportedAt: String): String = buildString {
    appendLine("SPLASHCONTROLL · MELHORES TEMPOS")
    appendLine("Atleta: ${athlete.name}")
    appendLine("Exportado em: $exportedAt")
    for (race in listOf(false, true)) {
        appendLine()
        appendLine(if (race) "PROVA" else "TREINO")
        var hasRecords = false
        for (style in recordStyles) {
            val history = if (race) emptyList() else athlete.trainingHistory.filter { it.style.equals(style, ignoreCase = true) }
                .map { AuthRepository.PerformanceEntry(distance = it.distance, time = it.time, date = it.date, title = it.title, comment = it.comment) }
            val records = bestRecords(athlete.recordEntries(style, race) + history, style, race)
            if (records.isEmpty()) continue
            hasRecords = true
            appendLine(recordStyleLabel(style))
            records.forEach { (meters, entry) ->
                appendLine("  $meters m — ${entry.time}")
                appendEntryNotes(entry)
            }
        }
        if (!hasRecords) appendLine("Sem tempos registados.")
    }
}.trimEnd()

// Preserve every stored record, including legacy distances and duplicate entries.
// This backup is deliberately not restricted to the personal-best page's events.
internal fun teamRecordsBackupText(athletes: List<AuthRepository.AthleteProfile>, exportedAt: String): String = buildString {
    appendLine("SPLASHCONTROLL · BACKUP DOS RECORDES")
    appendLine("Exportado em: $exportedAt")
    appendLine("Atletas: ${athletes.size}")
    for (athlete in athletes.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id }))) {
        appendLine()
        appendLine("==================================================")
        appendLine("ATLETA: ${athlete.name}")
        appendLine("Identificador: ${athlete.id}")
        for (race in listOf(false, true)) {
            appendLine()
            appendLine(if (race) "PROVA" else "TREINO")
            var hasRecords = false
            for (style in recordStyles) {
                val records = athlete.recordEntries(style, race)
                if (records.isEmpty()) continue
                hasRecords = true
                appendLine(recordStyleLabel(style))
                records.sortedWith(compareBy({ entry -> entry.distance.lowercase().removeSuffix("m").trim().toIntOrNull() ?: Int.MAX_VALUE }, { it.distance })).forEach { entry ->
                    appendLine("  Distância: ${entry.distance.ifBlank { "Não indicada" }} | Tempo: ${entry.time.ifBlank { "Não indicado" }}")
                    appendEntryNotes(entry)
                    if (entry.lactate.isNotBlank()) appendLine("    Lactato: ${entry.lactate}")
                    if (entry.bpmAvg.isNotBlank()) appendLine("    FC média: ${entry.bpmAvg}")
                    if (entry.bpmMax.isNotBlank()) appendLine("    FC máxima: ${entry.bpmMax}")
                }
            }
            if (!hasRecords) appendLine("Sem recordes registados.")
        }
    }
}.trimEnd()

private fun StringBuilder.appendEntryNotes(entry: AuthRepository.PerformanceEntry) {
    if (entry.date.isNotBlank()) appendLine("    Data: ${entry.date}")
    if (entry.title.isNotBlank()) appendLine("    Título: ${entry.title}")
    if (entry.comment.isNotBlank()) appendLine("    Comentário: ${entry.comment}")
}

