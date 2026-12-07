package com.island.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val IslandDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF001E2B),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF1E1B4B),
    background = Color(0xFF09090B),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF141417),
    onSurface = Color(0xFFF4F4F5),
    surfaceVariant = Color(0xFF1E1E23),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF2C2C32)
)

@Composable
fun IslandTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IslandDarkColorScheme,
        typography = Typography(),
        content = content
    )
}
