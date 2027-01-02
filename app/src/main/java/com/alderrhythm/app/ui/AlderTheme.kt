package com.alderrhythm.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Pump House Figma tokens (GZWUohgTq2zv8TCddbeBWw) + WCAG AA contrast adjustments for small text.
internal val PumpCoral = Color(0xFFFF6079)
internal val PumpCoralLight = Color(0xFFFF889C)
internal val PumpCoralDeep = Color(0xFFC81D4E) // ~5.9:1 contrast on white for buttons and small links
internal val PumpBlush = Color(0xFFFFF0F3)
internal val PumpBlushStrong = Color(0xFFFFDFE4)
internal val PumpInk = Color(0xFF040415)
internal val PumpInkSurface = Color(0xFF161626)
internal val PumpGold = Color(0xFFFFB432)
internal val PumpMuted = Color(0xFF56556B) // ~6.8:1 contrast on white

internal fun pumpHeroGradient(): Brush = Brush.linearGradient(
    colors = listOf(PumpCoral, Color(0xFFFF7A91), Color(0xFFFF96A8)),
)

internal fun pumpBadgeGradient(): Brush = Brush.linearGradient(
    colors = listOf(PumpCoral, Color(0xFFFF9AA9)),
)

internal fun pumpRewardGradient(dark: Boolean): Brush = if (dark) {
    Brush.linearGradient(listOf(Color(0xFF3A1626), Color(0xFF281322)))
} else {
    Brush.linearGradient(listOf(Color(0xFFFFEDF1), Color(0xFFFFF6F8)))
}

private val DayColors = lightColorScheme(
    primary = PumpCoralDeep,
    onPrimary = Color.White,
    primaryContainer = PumpBlushStrong,
    onPrimaryContainer = Color(0xFF3B0517),
    secondary = PumpInk,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9EDF7),
    onSecondaryContainer = PumpInk,
    tertiary = Color(0xFF9C4D00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF1D6),
    onTertiaryContainer = Color(0xFF3D1D00),
    background = Color(0xFFFCFCFE),
    onBackground = PumpInk,
    surface = Color(0xFFFCFCFE),
    onSurface = PumpInk,
    surfaceVariant = Color(0xFFF3F5FA),
    onSurfaceVariant = PumpMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PumpBlush,
    surfaceContainer = Color(0xFFF6F7FB),
    surfaceContainerHigh = Color(0xFFECEFF6),
    surfaceContainerHighest = Color(0xFFE3E7F0),
    outline = Color(0xFF7B7A8E),
    outlineVariant = Color(0xFFE6E8F0),
    error = Color(0xFFB31B3A),
    onError = Color.White,
)

private val NightColors = darkColorScheme(
    primary = Color(0xFFFF7E96),
    onPrimary = Color(0xFF470016),
    primaryContainer = Color(0xFF6B1531),
    onPrimaryContainer = Color(0xFFFFDFE4),
    secondary = Color(0xFFE9EDF7),
    onSecondary = PumpInk,
    secondaryContainer = Color(0xFF25243A),
    onSecondaryContainer = Color(0xFFF0F2FA),
    tertiary = PumpGold,
    onTertiary = Color(0xFF3A2400),
    tertiaryContainer = Color(0xFF4E3408),
    onTertiaryContainer = Color(0xFFFFE7BA),
    background = Color(0xFF0E0D16),
    onBackground = Color(0xFFF7F4F8),
    surface = Color(0xFF0E0D16),
    onSurface = Color(0xFFF7F4F8),
    surfaceVariant = Color(0xFF242336),
    onSurfaceVariant = Color(0xFFD0CEE0),
    surfaceContainerLowest = Color(0xFF13121E),
    surfaceContainerLow = PumpInkSurface,
    surfaceContainer = Color(0xFF1E1D2F),
    surfaceContainerHigh = Color(0xFF27263B),
    surfaceContainerHighest = Color(0xFF32314A),
    outline = Color(0xFF8C8AA2),
    outlineVariant = Color(0xFF32314A),
    error = Color(0xFFFFB0BE),
    onError = Color(0xFF560017),
)

private val defaults = Typography()
private val AlderTypography = defaults.copy(
    displaySmall = defaults.displaySmall.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = defaults.headlineLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = defaults.headlineMedium.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = defaults.titleLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = defaults.titleMedium.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = defaults.bodyLarge.copy(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = defaults.bodyMedium.copy(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = defaults.bodySmall.copy(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = defaults.labelLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = defaults.labelMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = defaults.labelSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp),
)

internal val LocalIsDark = androidx.compose.runtime.compositionLocalOf { false }

@Composable
internal fun AlderTheme(mode: String = "LIGHT", content: @Composable () -> Unit) {
    val dark = when (mode) { "DARK" -> true; "SYSTEM" -> isSystemInDarkTheme(); else -> false }
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalIsDark provides dark) {
    MaterialTheme(
        colorScheme = if (dark) NightColors else DayColors,
        typography = AlderTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(32.dp),
        ),
        content = content,
    )
    }
}
