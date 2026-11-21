package com.tripqot.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFFEA6F08),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE0C7),
    secondary = Color(0xFFED8936),
    background = Color(0xFFFFF8F3),
    surface = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB27A),
    onPrimary = Color(0xFF4A2400),
    primaryContainer = Color(0xFF6E3A00),
    secondary = Color(0xFFF0A15C),
    background = Color(0xFF101418),
    surface = Color(0xFF1A1F24),
)

@Composable
fun TripqotTheme(
    useDarkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (useDarkTheme) DarkColors else LightColors,
        content = content,
    )
}
