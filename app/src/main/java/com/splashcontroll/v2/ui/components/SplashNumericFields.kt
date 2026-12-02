package com.splashcontroll.v2.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.*
import com.splashcontroll.v2.ui.theme.SplashTheme

/**
 * Keyboard-safe ModalBottomSheet wrapper:
 * Always expands cleanly above the IME soft keyboard and handles scrolling + system nav bar insets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplashModalSheet(
    onDismiss: () -> Unit,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SplashTheme.colors.surface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/**
 * Digits-only numeric input for swim times (e.g. typing 10245 -> displays 1:02.45).
 * Works cleanly with Android's pure numeric keyboard without requiring ':' or '.'.
 */
@Composable
fun SplashSwimTimeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Tempo (min:seg.cc)",
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null
) {
    val isInvalid = value.isNotBlank() && parseSwimTimeMillis(value) == null
    SplashFormattedNumericField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        kind = NumericEntryKind.SwimTime,
        hint = "Só números: 10245 → 1:02.45 · 2890 → 0:28.90",
        errorText = if (isInvalid) "Tempo inválido (segundos de 00 a 59)." else null,
        imeAction = imeAction,
        onImeAction = onImeAction,
        modifier = modifier
    )
}

/**
 * Digits-only numeric input for dates (e.g. typing 05112026 -> displays 05/11/2026).
 */
@Composable
fun SplashDateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Data (DD/MM/AAAA)",
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null
) {
    val digitCount = value.count { it in '0'..'9' }
    val isInvalid = value.isNotBlank() && digitCount == 8 && !isValidCalendarInput(value)
    SplashFormattedNumericField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        kind = NumericEntryKind.Date,
        hint = "Só números: 05112026 → 05/11/2026",
        errorText = if (isInvalid) "Data inválida." else null,
        imeAction = imeAction,
        onImeAction = onImeAction,
        modifier = modifier
    )
}

/**
 * Digits-only numeric input for 24h clock times (e.g. typing 1830 -> displays 18:30).
 */
@Composable
fun SplashClockField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Hora (HH:MM)",
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null
) {
    val digits = value.filter { it in '0'..'9' }
    val isInvalid = digits.length == 4 && run {
        val hh = digits.substring(0, 2).toIntOrNull() ?: 99
        val mm = digits.substring(2, 4).toIntOrNull() ?: 99
        hh !in 0..23 || mm !in 0..59
    }
    SplashFormattedNumericField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        kind = NumericEntryKind.Clock,
        hint = "Só números: 1830 → 18:30",
        errorText = if (isInvalid) "Hora inválida (00:00 a 23:59)." else null,
        imeAction = imeAction,
        onImeAction = onImeAction,
        modifier = modifier
    )
}

/**
 * Pure numeric distance input (displays 'm' suffix cleanly, emits e.g. "100m").
 */
@Composable
fun SplashDistanceField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Distância (m)",
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null
) {
    val digits = value.filter { it in '0'..'9' }.take(5)
    OutlinedTextField(
        value = digits,
        onValueChange = { next ->
            val clean = next.filter { it in '0'..'9' }.take(5)
            onValueChange(if (clean.isEmpty()) "" else "${clean}m")
        },
        label = { Text(label) },
        suffix = { Text("m", fontWeight = FontWeight.Bold, color = SplashTheme.colors.textMuted) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { onImeAction?.invoke() },
            onDone = { onImeAction?.invoke() }
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SplashTheme.colors.brandPrimary,
            unfocusedBorderColor = SplashTheme.colors.border,
            focusedLabelColor = SplashTheme.colors.brandPrimary,
            cursorColor = SplashTheme.colors.brandPrimary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun SplashFormattedNumericField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    kind: NumericEntryKind,
    hint: String,
    errorText: String?,
    imeAction: ImeAction,
    onImeAction: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var raw by remember { mutableStateOf(numericEntryDigits(value, kind).let { TextFieldValue(it, TextRange(it.length)) }) }
    var lastEmitted by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (value != lastEmitted) {
            val digits = numericEntryDigits(value, kind)
            raw = TextFieldValue(digits, TextRange(digits.length))
            lastEmitted = value
        }
    }

    val transformation = remember(kind) {
        VisualTransformation { input ->
            val display = numericEntryDisplay(input.text, kind)
            TransformedText(
                AnnotatedString(display.text),
                object : OffsetMapping {
                    override fun originalToTransformed(offset: Int) = display.originalToDisplay(offset)
                    override fun transformedToOriginal(offset: Int) = display.displayToOriginal(offset)
                }
            )
        }
    }

    OutlinedTextField(
        value = raw,
        onValueChange = { edited ->
            val digits = numericEntryDigits(edited.text, kind)
            val hasSeparators = edited.text.any { it !in '0'..'9' }
            fun pos(offset: Int) = if (hasSeparators) digits.length else offset.coerceIn(0, digits.length)
            raw = TextFieldValue(digits, TextRange(pos(edited.selection.start), pos(edited.selection.end)))
            val formatted = numericEntryDisplay(digits, kind).text
            lastEmitted = formatted
            onValueChange(formatted)
        },
        label = { Text(label) },
        supportingText = if (errorText != null || focused) {
            { Text(errorText ?: hint, fontSize = 11.sp) }
        } else null,
        isError = errorText != null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction?.invoke() },
            onNext = { onImeAction?.invoke() }
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SplashTheme.colors.brandPrimary,
            unfocusedBorderColor = SplashTheme.colors.border,
            focusedLabelColor = SplashTheme.colors.brandPrimary,
            cursorColor = SplashTheme.colors.brandPrimary
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
    )
}
