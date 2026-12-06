package com.opensro.mobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SroColors {
    val Background = Color(0xFF101820)
    val Surface = Color(0xFF16212C)
    val SurfaceVariant = Color(0xFF1E2D3B)
    val GoldPrimary = Color(0xFFD4A84B)
    val GoldDim = Color(0xFF8F6F2E)
    val IceSecondary = Color(0xFF8FB8C9)
    val TextPrimary = Color(0xFFE6EEF2)
    val TextMuted = Color(0xFF93AAB8)
    val Danger = Color(0xFFE05A5A)
}

private val OpenSroDarkColorScheme = darkColorScheme(
    primary = SroColors.GoldPrimary,
    onPrimary = SroColors.Background,
    secondary = SroColors.IceSecondary,
    onSecondary = SroColors.Background,
    background = SroColors.Background,
    onBackground = SroColors.TextPrimary,
    surface = SroColors.Surface,
    onSurface = SroColors.TextPrimary,
    surfaceVariant = SroColors.SurfaceVariant,
    onSurfaceVariant = SroColors.TextMuted,
    outline = SroColors.GoldDim,
    error = SroColors.Danger,
    onError = SroColors.TextPrimary,
)

@Composable
fun OpenSroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OpenSroDarkColorScheme,
        content = content,
    )
}
