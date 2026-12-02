package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioColors.AccentAmber,
    onPrimary = StudioColors.BgDeep,
    primaryContainer = StudioColors.AccentAmberMuted,
    onPrimaryContainer = StudioColors.AccentAmber,
    secondary = StudioColors.AccentCyan,
    onSecondary = StudioColors.BgDeep,
    secondaryContainer = StudioColors.AccentCyanMuted,
    onSecondaryContainer = StudioColors.AccentCyan,
    background = StudioColors.BgDeep,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.SurfacePanel,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.SurfaceElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.BorderSubtle,
    outlineVariant = StudioColors.BorderStrong,
    error = StudioColors.PlayheadRed,
    onError = StudioColors.TextPrimary
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp)
)

@Composable
fun KineGraphTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
