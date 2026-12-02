package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioColors.AccentAmber,
    onPrimary = StudioColors.BgDeep,
    secondary = StudioColors.AccentCyan,
    onSecondary = StudioColors.BgDeep,
    tertiary = StudioColors.LayerNullDot,
    background = StudioColors.BgDeep,
    onBackground = StudioColors.TextPrimary,
    surface = StudioColors.SurfacePanel,
    onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.SurfaceElevated,
    onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.BorderSubtle,
    outlineVariant = StudioColors.BorderStrong,
    error = StudioColors.DangerRed,
    onError = StudioColors.TextPrimary
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun FrameCutTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}

@Composable
fun KineGraphTheme(
    content: @Composable () -> Unit
) {
    FrameCutTheme(content = content)
}
