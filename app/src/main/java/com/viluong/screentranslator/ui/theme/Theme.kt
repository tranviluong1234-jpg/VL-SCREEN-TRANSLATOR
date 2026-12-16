package com.viluong.screentranslator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LiquidGlassColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF062033),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF042F24),
    tertiary = Color(0xFFA78BFA),
    background = Color(0xFF070D1A),
    surface = Color(0x1FFFFFFF),
    surfaceVariant = Color(0x2BFFFFFF),
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0x4DFFFFFF),
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519)
)

@Composable
fun ViLuongTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiquidGlassColorScheme,
        content = content
    )
}
