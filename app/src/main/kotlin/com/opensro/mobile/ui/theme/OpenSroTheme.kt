package com.opensro.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SroColors {
    val Background = Color(0xFF0E141B)
    val Surface = Color(0xFF16202A)
    val SurfaceElevated = Color(0xFF1E2A36)
    val Border = Color(0xFF2B3A4B)
    val Gold = Color(0xFFE3B341)
    val GoldMuted = Color(0xFFA68129)
    val Crimson = Color(0xFFE05252)
    val Emerald = Color(0xFF3FB950)
    val Azure = Color(0xFF4EA8DE)
    val Teal = Color(0xFF2EC4B6)
    val Violet = Color(0xFFA371F7)
    val TextPrimary = Color(0xFFE6EDF3)
    val TextSecondary = Color(0xFF8B949E)
}

private val OpenSroDarkColorScheme = darkColorScheme(
    primary = SroColors.Gold,
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF3A2E14),
    onPrimaryContainer = SroColors.Gold,
    secondary = SroColors.Azure,
    onSecondary = Color(0xFF0A1929),
    secondaryContainer = Color(0xFF1B334B),
    onSecondaryContainer = SroColors.Azure,
    tertiary = SroColors.Emerald,
    background = SroColors.Background,
    onBackground = SroColors.TextPrimary,
    surface = SroColors.Surface,
    onSurface = SroColors.TextPrimary,
    surfaceVariant = SroColors.SurfaceElevated,
    onSurfaceVariant = SroColors.TextSecondary,
    outline = SroColors.Border,
    error = SroColors.Crimson,
    onError = Color.White,
)

@Composable
fun OpenSroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OpenSroDarkColorScheme,
        content = content,
    )
}
