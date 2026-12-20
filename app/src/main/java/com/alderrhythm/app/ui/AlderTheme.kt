package com.alderrhythm.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DayColors = lightColorScheme(
    primary = Color(0xFF395F4D), onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E9DA), onPrimaryContainer = Color(0xFF123B29),
    secondary = Color(0xFF8A5B46), secondaryContainer = Color(0xFFF6DFD1),
    background = Color(0xFFFFF9F3), surface = Color(0xFFFFF9F3),
    surfaceVariant = Color(0xFFE5E8DE), onSurface = Color(0xFF1C2820),
)
private val NightColors = darkColorScheme(
    primary = Color(0xFFA7D1B2), onPrimary = Color(0xFF103D29),
    primaryContainer = Color(0xFF294D39), onPrimaryContainer = Color(0xFFC4EBD0),
    secondary = Color(0xFFE7BBA2), secondaryContainer = Color(0xFF624536),
    background = Color(0xFF141D17), surface = Color(0xFF141D17),
    surfaceVariant = Color(0xFF404C42), onSurface = Color(0xFFE0E6DB),
)

@Composable
internal fun AlderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) NightColors else DayColors, content = content)
}
