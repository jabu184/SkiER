package com.skier.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AlpineNavy = Color(0xFF0B1320)
val AlpineSurface = Color(0xFF141F33)
val AlpineSurfaceVariant = Color(0xFF1E2D47)
val GlacierCyan = Color(0xFF38BDF8)
val SafetyOrange = Color(0xFFFF6B35)

val PisteGreen = Color(0xFF2ECC71)
val PisteBlue = Color(0xFF3498DB)
val PisteRed = Color(0xFFE74C3C)
val PisteBlack = Color(0xFF111111)

private val SkiErDarkColorScheme = darkColorScheme(
    primary = GlacierCyan,
    onPrimary = Color(0xFF04131E),
    secondary = SafetyOrange,
    onSecondary = Color.White,
    background = AlpineNavy,
    onBackground = Color(0xFFF1F5F9),
    surface = AlpineSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = AlpineSurfaceVariant,
    onSurfaceVariant = Color(0xFFB8C7DC)
)

@Composable
fun SkiErTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SkiErDarkColorScheme,
        content = content
    )
}
