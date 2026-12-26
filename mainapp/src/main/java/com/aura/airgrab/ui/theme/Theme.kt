package com.aura.airgrab.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AuraBackground = Color(0xFF0B0F17)
val AuraSurface = Color(0xFF111826)
val AuraSurfaceElevated = Color(0xFF162033)
val AuraBlue = Color(0xFF3D8BFF)
val AuraBlueDark = Color(0xFF1E5FD1)
val AuraTextPrimary = Color(0xFFF2F5FA)
val AuraTextSecondary = Color(0xFF8B97AC)
val AuraDivider = Color(0xFF1E2A3D)

private val AuraDarkScheme = darkColorScheme(
    primary = AuraBlue,
    onPrimary = Color.White,
    secondary = AuraBlueDark,
    background = AuraBackground,
    onBackground = AuraTextPrimary,
    surface = AuraSurface,
    onSurface = AuraTextPrimary,
    surfaceVariant = AuraSurfaceElevated,
    outline = AuraDivider
)

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuraDarkScheme,
        content = content
    )
}
