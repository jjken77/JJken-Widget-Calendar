package com.jjken.calendar.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val JJkenTeal = Color(0xFF239C92)
val JJkenTealDark = Color(0xFF14756D)
val JJkenTealSoft = Color(0xFFE4F4F0)
val JJkenInk = Color(0xFF1B2C29)
val JJkenMuted = Color(0xFF6E8480)
val JJkenPage = Color(0xFFF5FAF8)
val JJkenGridLine = Color(0xFFE3EFEB)
val JJkenDanger = Color(0xFFC24E4E)

private val JJkenLightColors = lightColorScheme(
    primary = JJkenTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F2EC),
    onPrimaryContainer = JJkenTealDark,
    secondary = JJkenTealDark,
    onSecondary = Color.White,
    background = JJkenPage,
    onBackground = JJkenInk,
    surface = Color.White,
    onSurface = JJkenInk,
    surfaceVariant = Color(0xFFEEF6F3),
    onSurfaceVariant = JJkenMuted,
    outline = Color(0xFF9AB0AA),
    outlineVariant = JJkenGridLine,
    error = Color(0xFFB3261E),
)

@Composable
fun JJkenTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = JJkenLightColors, content = content)
}

