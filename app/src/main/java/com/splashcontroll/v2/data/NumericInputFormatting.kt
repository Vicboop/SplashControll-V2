package com.splashcontroll.v2.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

internal enum class NumericEntryKind(val limit: Int) { SwimTime(10), Date(8), Year(4), Clock(4) }
internal data class NumericEntryDisplay(val text: String, val digitPositions: List<Int>) {
    fun originalToDisplay(offset: Int): Int = if (digitPositions.isEmpty()) 0 else
        if (offset <= 0) digitPositions.first() else digitPositions[offset.coerceAtMost(digitPositions.size) - 1] + 1
    fun displayToOriginal(offset: Int): Int = digitPositions.count { it < offset }
}
internal fun numericEntryDisplay(raw: String, kind: NumericEntryKind): NumericEntryDisplay {
    val digits = raw.filter { it in '0'..'9' }.take(kind.limit)
    if (digits.isEmpty()) return NumericEntryDisplay("", emptyList())
    val padded = if (kind == NumericEntryKind.SwimTime) digits.padStart(5, '0') else digits
    val padding = padded.length - digits.length
    val positions = mutableListOf<Int>()
    val text = buildString {
        padded.forEachIndexed { index, digit ->
            when (kind) {
                NumericEntryKind.Date -> if (index == 2 || index == 4) append('/')
                NumericEntryKind.Clock -> if (index == 2) append(':')
                NumericEntryKind.SwimTime -> if (index == padded.length - 4) append(':') else if (index == padded.length - 2) append('.')
                NumericEntryKind.Year -> Unit
            }
            if (index >= padding) positions.add(length)
            append(digit)
        }
    }
    return NumericEntryDisplay(text, positions)
}
internal fun numericEntryDigits(value: String, kind: NumericEntryKind): String {
    val clean = value.trim()
    if (kind == NumericEntryKind.SwimTime && (':' in clean || '.' in clean || ',' in clean)) {
        val normalized = clean.replace(',', '.')
        if (Regex("""^(\d+:)?\d{1,2}(\.\d{1,2})?$""").matches(normalized)) {
            parseSwimTimeMillis(normalized)?.takeIf { it >= 0 }?.let { millis ->
                val minutes = millis / 60000
                val seconds = millis / 1000 % 60
                val hundredths = millis / 10 % 100
                return (minutes * 10000 + seconds * 100 + hundredths).toString().take(kind.limit)
            }
        }
    }
    if (kind == NumericEntryKind.Date) {
        Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(clean)?.let { return it.groupValues[3] + it.groupValues[2] + it.groupValues[1] }
        Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""").matchEntire(clean)?.let { return it.groupValues[1].padStart(2, '0') + it.groupValues[2].padStart(2, '0') + it.groupValues[3] }
    }
    if (kind == NumericEntryKind.Clock) {
        Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(clean)?.let { return it.groupValues[1].padStart(2, '0') + it.groupValues[2] }
    }
    return clean.filter { it in '0'..'9' }.take(kind.limit)
}
internal fun isValidCalendarInput(value: String, allowYearOnly: Boolean = false): Boolean {
    if (allowYearOnly && Regex("""\d{4}""").matches(value)) return value.toInt() in 1900..2099
    if (!Regex("""\d{2}/\d{2}/\d{4}""").matches(value)) return false
    val position = ParsePosition(0)
    val parser = SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).apply { isLenient = false }
    return parser.parse(value, position) != null && position.index == value.length
}

