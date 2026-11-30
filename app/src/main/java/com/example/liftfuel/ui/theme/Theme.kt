package com.example.liftfuel.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LiftFuelColors = darkColorScheme(
    primary = Amber,
    onPrimary = OnAmber,
    primaryContainer = AmberContainer,
    onPrimaryContainer = Amber,
    secondary = TextSecondary,
    onSecondary = Background,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerLow = Background,
    outline = Outline,
    outlineVariant = Outline,
    error = Danger,
)

/** The app is always dark, like the design; dynamic (wallpaper) colours are not used. */
@Composable
fun LiftFuelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LiftFuelColors,
        typography = Typography,
        content = content,
    )
}
