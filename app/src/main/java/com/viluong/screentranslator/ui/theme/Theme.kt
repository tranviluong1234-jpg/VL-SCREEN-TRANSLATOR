package com.viluong.screentranslator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val WhiteBlueVioletGlassScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),          // Blue-violet (Lam tím)
    onPrimary = Color.White,
    secondary = Color(0xFF2563EB),        // Luminous azure blue
    onSecondary = Color.White,
    tertiary = Color(0xFF7C3AED),         // Deep violet
    background = Color(0xFFF8FAFF),       // Crisp white-porcelain base
    surface = Color(0xCCFFFFFF),          // Frosted white glass
    surfaceVariant = Color(0xFFE0E7FF),   // Soft indigo-tinted glass
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF1E1B4B),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0x99C7D2FE),
    error = Color(0xFFE11D48),
    onError = Color.White
)

@Composable
fun ViLuongTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = WhiteBlueVioletGlassScheme,
        content = content
    )
}
