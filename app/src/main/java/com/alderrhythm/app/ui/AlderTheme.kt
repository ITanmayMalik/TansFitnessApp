package com.alderrhythm.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DayColors = lightColorScheme(
    primary = Color(0xFF862650), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E7), onPrimaryContainer = Color(0xFF420D2A),
    secondary = Color(0xFF655083), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE0FF), onSecondaryContainer = Color(0xFF271442),
    tertiary = Color(0xFF982F46), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDADD), onTertiaryContainer = Color(0xFF3C0817),
    background = Color(0xFFFFF7F9), onBackground = Color(0xFF271725),
    surface = Color(0xFFFFF7F9), onSurface = Color(0xFF271725),
    surfaceVariant = Color(0xFFF5E2EB), onSurfaceVariant = Color(0xFF5D4556),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFEFF5),
    surfaceContainer = Color(0xFFFDE9F2), surfaceContainerHigh = Color(0xFFF5E1EC),
    surfaceContainerHighest = Color(0xFFEDD9E5),
    outline = Color(0xFF816878), outlineVariant = Color(0xFFDECAD8),
    error = Color(0xFFA22943), onError = Color.White,
)

private val NightColors = darkColorScheme(
    primary = Color(0xFFFFAFCD), onPrimary = Color(0xFF510B2D),
    primaryContainer = Color(0xFF742243), onPrimaryContainer = Color(0xFFFFD9E7),
    secondary = Color(0xFFD8BFFA), onSecondary = Color(0xFF3A2855),
    secondaryContainer = Color(0xFF4D3969), onSecondaryContainer = Color(0xFFEDE0FF),
    tertiary = Color(0xFFFFB2BF), onTertiary = Color(0xFF5B172A),
    tertiaryContainer = Color(0xFF77243B), onTertiaryContainer = Color(0xFFFFDADD),
    background = Color(0xFF1A111C), onBackground = Color(0xFFF9E8F1),
    surface = Color(0xFF1A111C), onSurface = Color(0xFFF9E8F1),
    surfaceVariant = Color(0xFF493746), onSurfaceVariant = Color(0xFFE3CEDB),
    surfaceContainerLowest = Color(0xFF150D18), surfaceContainerLow = Color(0xFF231928),
    surfaceContainer = Color(0xFF2B1F31), surfaceContainerHigh = Color(0xFF35273B),
    surfaceContainerHighest = Color(0xFF403045),
    outline = Color(0xFFA88EA0), outlineVariant = Color(0xFF583F51),
    error = Color(0xFFFFB0B9), onError = Color(0xFF5F1528),
)

private val defaults = Typography()
private val AlderTypography = defaults.copy(
    displaySmall = defaults.displaySmall.copy(fontFamily = FontFamily.Serif, fontSize = 40.sp, lineHeight = 43.sp),
    headlineLarge = defaults.headlineLarge.copy(fontFamily = FontFamily.Serif, fontSize = 33.sp, lineHeight = 38.sp),
    headlineMedium = defaults.headlineMedium.copy(fontFamily = FontFamily.Serif, fontSize = 28.sp, lineHeight = 34.sp),
    titleLarge = defaults.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = defaults.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = defaults.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
internal fun AlderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) NightColors else DayColors,
        typography = AlderTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(32.dp),
        ),
        content = content,
    )
}
