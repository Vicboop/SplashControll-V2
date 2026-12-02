package com.splashcontroll.v2.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.splashcontroll.v2.data.AppThemeMode

@Immutable
data class SplashPalette(
    val mode: AppThemeMode,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val brandPrimary: Color,
    val brandAccent: Color,
    val aquatic: Color,
    val success: Color,
    val warning: Color,
    val pbGold: Color,
    val error: Color,
    val onBrand: Color,
    val timerRun: Color,
    val timerRest: Color,
    val timerPause: Color,
    val timerIdle: Color
)

private val LightPalette = SplashPalette(
    mode = AppThemeMode.LIGHT,
    isDark = false,
    background = Color(0xFFF6F7FA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF0F3F8),
    surfaceElevated = Color(0xFFFFFFFF),
    border = Color(0xFFE2E7F0),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563),
    textMuted = Color(0xFF6B7280),
    brandPrimary = Color(0xFFD91E36),
    brandAccent = Color(0xFFFF6B2B),
    aquatic = Color(0xFF0088A8),
    success = Color(0xFF15803D),
    warning = Color(0xFFD97706),
    pbGold = Color(0xFFB45309),
    error = Color(0xFFDC2626),
    onBrand = Color.White,
    timerRun = Color(0xFF15803D),
    timerRest = Color(0xFFD97706),
    timerPause = Color(0xFF0088A8),
    timerIdle = Color(0xFF64748B)
)

private val DarkPalette = SplashPalette(
    mode = AppThemeMode.DARK,
    isDark = true,
    background = Color(0xFF0A1019),
    surface = Color(0xFF131C2B),
    surfaceVariant = Color(0xFF1C283C),
    surfaceElevated = Color(0xFF1E2B40),
    border = Color(0xFF2B3A52),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    brandPrimary = Color(0xFFF43F5E),
    brandAccent = Color(0xFFFF7A3D),
    aquatic = Color(0xFF22D3EE),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    pbGold = Color(0xFFFACC15),
    error = Color(0xFFF87171),
    onBrand = Color.White,
    timerRun = Color(0xFF22C55E),
    timerRest = Color(0xFFF59E0B),
    timerPause = Color(0xFF38BDF8),
    timerIdle = Color(0xFF94A3B8)
)

private val PoolsidePalette = SplashPalette(
    mode = AppThemeMode.POOLSIDE,
    isDark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEFF6FF),
    surfaceElevated = Color(0xFFF8FAFC),
    border = Color(0xFF0F172A),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF0F172A),
    textMuted = Color(0xFF334155),
    brandPrimary = Color(0xFFC8001A),
    brandAccent = Color(0xFFE64A00),
    aquatic = Color(0xFF005F7A),
    success = Color(0xFF0B6E2E),
    warning = Color(0xFFB45309),
    pbGold = Color(0xFF92400E),
    error = Color(0xFFB91C1C),
    onBrand = Color.White,
    timerRun = Color(0xFF0B6E2E),
    timerRest = Color(0xFFC2410C),
    timerPause = Color(0xFF0369A1),
    timerIdle = Color(0xFF0F172A)
)

val LocalSplashColors = staticCompositionLocalOf { LightPalette }

object SplashTheme {
    val colors: SplashPalette
        @Composable get() = LocalSplashColors.current
}

private val SplashTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp)
)

@Composable
fun SplashV2Theme(
    mode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val palette = when (mode) {
        AppThemeMode.LIGHT -> LightPalette
        AppThemeMode.DARK -> DarkPalette
        AppThemeMode.POOLSIDE -> PoolsidePalette
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.brandPrimary,
            onPrimary = palette.onBrand,
            secondary = palette.aquatic,
            onSecondary = Color.Black,
            tertiary = palette.brandAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = palette.brandPrimary,
            onPrimary = palette.onBrand,
            secondary = palette.aquatic,
            onSecondary = Color.White,
            tertiary = palette.brandAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
            onError = Color.White
        )
    }

    CompositionLocalProvider(LocalSplashColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SplashTypography,
            content = content
        )
    }
}

fun strokeLabelPt(style: String): String = when (style.trim()) {
    "Freestyle" -> "Livres"
    "Backstroke" -> "Costas"
    "Breaststroke" -> "Bruços"
    "Butterfly" -> "Mariposa"
    "Medley" -> "Estilos"
    "Open Water" -> "Águas Abertas"
    else -> style
}

fun strokeColor(style: String): Color = when (style.trim()) {
    "Freestyle" -> Color(0xFF0088A8)
    "Backstroke" -> Color(0xFF2563EB)
    "Breaststroke" -> Color(0xFF16A34A)
    "Butterfly" -> Color(0xFFD91E36)
    "Medley" -> Color(0xFF9333EA)
    "Open Water" -> Color(0xFF0D9488)
    else -> Color(0xFF64748B)
}
