package com.splashcontroll.v2.data

import java.text.Normalizer

internal data class ImportedSwimTime(
    val style: String,
    val distance: String,
    val time: String,
    val season: String,
    val openWater: Boolean = false
)

internal data class ImportedAthleteCard(
    val nickname: String,
    val fullName: String,
    val coachNote: String = "",
    val times: List<ImportedSwimTime> = emptyList()
)

private val articleRegex = Regex("""<article\s+class="card">([\s\S]*?)</article>""", RegexOption.IGNORE_CASE)
private val nickRegex = Regex("""<div\s+class="nick">\s*([^<]+?)\s*</div>""", RegexOption.IGNORE_CASE)
private val fullRegex = Regex("""<div\s+class="full">\s*([^<]+?)(?:\s*·|\s*<span|\s*</div>)""", RegexOption.IGNORE_CASE)
private val noteRegex = Regex("""<blockquote\s+class="note">\s*<p>([\s\S]*?)</p>""", RegexOption.IGNORE_CASE)
private val eventRegex = Regex(
    """<div\s+class="ev">\s*<div\s+class="name">\s*(\d+)\s*<small>\s*([^<]+?)\s*</small>\s*</div>\s*<div\s+class="track">([\s\S]*?)</div>\s*<div\s+class="gain""",
    RegexOption.IGNORE_CASE
)
private val cellRegex = Regex(
    """<div\s+class="cell([^"]*)"[^>]*>\s*<small>\s*([^<]*?)\s*</small>\s*([^<]*?)\s*</div>""",
    RegexOption.IGNORE_CASE
)
private val openWaterRegex = Regex("""<div\s+class="aa">[\s\S]*?<ul>([\s\S]*?)</ul>""", RegexOption.IGNORE_CASE)
private val openWaterItemRegex = Regex(
    """<li>\s*(\d+)\s*([A-Za-zÀ-ÿ]*)\s+([0-9:.]+)\s*(?:<span>\s*([^<]*?)\s*</span>)?\s*</li>""",
    RegexOption.IGNORE_CASE
)

/** Parses an HTML evolution sheet (e.g. "Calhaus Náuticos") into structured athlete cards and times. */
internal fun parseHtmlEvolutionSheet(html: String): List<ImportedAthleteCard> =
    articleRegex.findAll(html).mapNotNull { match ->
        val cardHtml = match.groupValues[1]
        val nick = nickRegex.find(cardHtml)?.groupValues?.get(1)?.let(::decodeHtml)?.trim().orEmpty()
        val full = fullRegex.find(cardHtml)?.groupValues?.get(1)?.let(::decodeHtml)?.trim().orEmpty()
        if (nick.isBlank() && full.isBlank()) return@mapNotNull null
        val note = noteRegex.find(cardHtml)?.groupValues?.get(1)?.let(::decodeHtml)?.trim().orEmpty()

        val poolTimes = eventRegex.findAll(cardHtml).flatMap { ev ->
            val distance = "${ev.groupValues[1].trim()}m"
            val style = mapPortugueseSwimStyle(ev.groupValues[2]) ?: return@flatMap emptySequence()
            val trackHtml = ev.groupValues[3]
            cellRegex.findAll(trackHtml).mapNotNull { cell ->
                val classes = cell.groupValues[1].lowercase()
                if ("empty" in classes || "dq" in classes) return@mapNotNull null
                val season = decodeHtml(cell.groupValues[2]).trim()
                val rawTime = decodeHtml(cell.groupValues[3]).trim()
                val normalized = normalizeImportedSwimTime(rawTime) ?: return@mapNotNull null
                ImportedSwimTime(style = style, distance = distance, time = normalized, season = season, openWater = false)
            }
        }.toList()

        val aaTimes = openWaterRegex.findAll(cardHtml).flatMap { aa ->
            openWaterItemRegex.findAll(aa.groupValues[1]).mapNotNull { li ->
                val distance = "${li.groupValues[1].trim()}m"
                val rawTime = li.groupValues[3].trim()
                val season = decodeHtml(li.groupValues[4]).trim()
                val normalized = normalizeImportedSwimTime(rawTime) ?: return@mapNotNull null
                ImportedSwimTime(style = "Open Water", distance = distance, time = normalized, season = season, openWater = true)
            }
        }.toList()

        ImportedAthleteCard(
            nickname = nick,
            fullName = full,
            coachNote = note,
            times = poolTimes + aaTimes
        )
    }.toList()

internal fun mapPortugueseSwimStyle(raw: String): String? =
    when (foldText(raw)) {
        "livres", "livre", "crol", "freestyle", "l" -> "Freestyle"
        "costas", "costa", "backstroke", "c" -> "Backstroke"
        "brucos", "bruco", "breaststroke", "b" -> "Breaststroke"
        "mariposa", "butterfly", "m" -> "Butterfly"
        "estilos", "estilo", "medley", "e" -> "Medley"
        "aguas abertas", "open water", "aa" -> "Open Water"
        else -> null
    }

/** Converts times such as `16`, `34.7`, `1:15`, or `1:09.34` into standard swim format (`0:16.00`, `1:09.34`). */
internal fun normalizeImportedSwimTime(raw: String): String? {
    val clean = raw.trim().replace(',', '.')
    if (clean.isBlank() || clean == "—" || clean == "-" || clean.equals("dq", ignoreCase = true)) return null
    val millis = parseSwimTimeMillis(clean) ?: return null
    if (millis <= 0L) return null
    val totalSec = millis / 1000L
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    val cs = (millis % 1000L) / 10L
    return "%d:%02d.%02d".format(minutes, seconds, cs)
}

/** Uses the event date when available and an approximate date for legacy season columns. */
internal fun seasonToHistoryDate(season: String): String {
    val explicitDate = season.substringAfterLast('·').trim()
    if (isValidCalendarInput(explicitDate)) return explicitDate
    val s = foldText(season)
    return when {
        "24/25" in s -> "15/06/2025"
        "inicio 25/26" in s || "inicio25/26" in s -> "15/10/2025"
        "fim 25/26" in s || "fim25/26" in s -> "15/06/2026"
        "26/27" in s -> "05/11/2026"
        else -> "05/11/2026"
    }
}

/** Matches an imported card to an existing athlete by full name, nickname, or shared name tokens. */
internal fun matchAthleteProfile(
    card: ImportedAthleteCard,
    athletes: List<AuthRepository.AthleteProfile>
): AuthRepository.AthleteProfile? {
    val fullFold = foldText(card.fullName)
    val nickFold = foldText(card.nickname)
    // 1. Exact full name or nickname match
    athletes.firstOrNull {
        val nameFold = foldText(it.name)
        nameFold.isNotBlank() && (nameFold == fullFold || nameFold == nickFold)
    }?.let { return it }

    // 2. All tokens of athlete name appear in card fullName (or vice-versa for multi-word names)
    val fullTokens = fullFold.split(" ").filter { it.length >= 2 }.toSet()
    if (fullTokens.isNotEmpty()) {
        athletes.firstOrNull { athlete ->
            val aTokens = foldText(athlete.name).split(" ").filter { it.length >= 2 }
            aTokens.size >= 2 && aTokens.all { it in fullTokens }
        }?.let { return it }

        athletes.firstOrNull { athlete ->
            val aTokens = foldText(athlete.name).split(" ").filter { it.length >= 2 }.toSet()
            fullTokens.size >= 2 && fullTokens.all { it in aTokens }
        }?.let { return it }

        // First + last name match
        if (fullTokens.size >= 2) {
            val first = fullFold.substringBefore(" ")
            val last = fullFold.substringAfterLast(" ")
            athletes.singleOrNull { athlete ->
                val aFold = foldText(athlete.name)
                aFold.startsWith("$first ") && aFold.endsWith(" $last")
            }?.let { return it }
        }
    }

    // 3. Unique first-name or nickname match
    if (nickFold.length >= 2) {
        athletes.singleOrNull { athlete ->
            val aTokens = foldText(athlete.name).split(" ").filter { it.isNotBlank() }
            nickFold in aTokens
        }?.let { return it }
    }
    return null
}

private fun foldText(value: String): String =
    Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("\\s+"), " ")

private fun decodeHtml(value: String): String =
    value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("<[^>]+>"), "")

