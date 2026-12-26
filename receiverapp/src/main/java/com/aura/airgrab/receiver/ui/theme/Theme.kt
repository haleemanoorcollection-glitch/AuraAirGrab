package com.aura.airgrab.receiver.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AuraBackground = Color(0xFF0B0F17)
val AuraSurface = Color(0xFF111826)
val AuraBlue = Color(0xFF3D8BFF)
val AuraTextPrimary = Color(0xFFF2F5FA)
val AuraTextSecondary = Color(0xFF8B97AC)

private val Scheme = darkColorScheme(
    primary = AuraBlue,
    onPrimary = Color.White,
    background = AuraBackground,
    onBackground = AuraTextPrimary,
    surface = AuraSurface,
    onSurface = AuraTextPrimary
)

@Composable
fun AuraReceiverTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
