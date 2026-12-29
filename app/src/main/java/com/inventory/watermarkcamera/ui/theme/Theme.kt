package com.inventory.watermarkcamera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4080FF),
    onPrimary = Color.White,
    secondary = Color(0xFFFF9A2E),
    onSecondary = Color.Black,
    background = Color(0xFF0E1117),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF21262D),
    onSurfaceVariant = Color(0xFFB1BAC4)
)

@Composable
fun InventoryWatermarkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
