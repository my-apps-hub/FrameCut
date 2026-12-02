package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.OffscreenEffectsEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import java.util.Locale

val StudioSwatchPalette = listOf(
    "#F3F4F6", "#D1D5DB", "#9AA1B2", "#101217",
    "#F59E0B", "#D97706", "#22D3EE", "#0891B2",
    "#10B981", "#EF4444", "#E11D48", "#A78BFA"
)

@Composable
fun PanelSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.BorderSubtle)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(Locale.US),
            style = MaterialTheme.typography.titleSmall,
            color = StudioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        trailing?.invoke()
    }
}

@Composable
fun ToolPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = StudioColors.AccentAmber,
    testTagName: String? = null
) {
    val bg = if (selected) accentColor.copy(alpha = 0.18f) else StudioColors.SurfaceControl
    val borderColor = if (selected) accentColor else StudioColors.BorderSubtle
    val contentColor = if (selected) accentColor else StudioColors.TextSecondary

    Row(
        modifier = modifier
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun CompactIconToggle(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = StudioColors.AccentAmber,
    testTagName: String? = null
) {
    val bg = if (selected) accentColor.copy(alpha = 0.18f) else StudioColors.SurfaceControl
    val border = if (selected) accentColor else StudioColors.BorderSubtle
    val tint = if (selected) accentColor else StudioColors.TextSecondary

    Box(
        modifier = modifier
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .size(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}

/**
 * Precision NLE property row with optional Stopwatch + Keyframe diamond, draggable numeric scrub pill,
 * and fine slider.
 */
@Composable
fun PrecisionPropertySlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabledBadge: String? = null,
    isAnimated: Boolean = false,
    hasKeyframeAtCurrentFrame: Boolean = false,
    onToggleStopwatch: (() -> Unit)? = null,
    onToggleKeyframe: (() -> Unit)? = null,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    decimals: Int = 1,
    scrubSensitivity: Float = 0.5f
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (onToggleStopwatch != null) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .clickable(enabled = enabled, onClick = onToggleStopwatch),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isAnimated) Icons.Filled.Timer else Icons.Outlined.Timer,
                            contentDescription = "Toggle animation for $label",
                            tint = when {
                                !enabled -> StudioColors.TextMuted.copy(alpha = 0.4f)
                                isAnimated -> StudioColors.AccentCyan
                                else -> StudioColors.TextMuted
                            },
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                }
                if (onToggleKeyframe != null) {
                    val diamondColor = when {
                        !enabled -> StudioColors.TextMuted.copy(alpha = 0.3f)
                        hasKeyframeAtCurrentFrame -> StudioColors.AccentAmber
                        else -> StudioColors.TextMuted
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .clickable(enabled = enabled, onClick = onToggleKeyframe),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (hasKeyframeAtCurrentFrame) "◆" else "◇",
                            color = diamondColor,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) StudioColors.TextSecondary else StudioColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (disabledBadge != null) {
                Text(
                    text = disabledBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioColors.AccentCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.AccentCyanMuted)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                val formatted = if (decimals == 0) {
                    "${value.toInt()}$unit"
                } else {
                    String.format(Locale.US, "%.${decimals}f%s", value, unit)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.BgDeep)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(3.dp))
                        .pointerInput(enabled, value, valueRange) {
                            if (!enabled) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = { onDragStart() },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() },
                                onHorizontalDrag = { _, dragAmount ->
                                    val next = (value + dragAmount * scrubSensitivity)
                                        .coerceIn(valueRange.start, valueRange.endInclusive)
                                    onValueChange(next)
                                }
                            )
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = formatted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (isAnimated) StudioColors.AccentAmber else StudioColors.TextPrimary
                    )
                }
            }
        }

        if (disabledBadge == null) {
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = {
                    onDragStart()
                    onValueChange(it)
                },
                onValueChangeFinished = onDragEnd,
                valueRange = valueRange,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                colors = SliderDefaults.colors(
                    thumbColor = if (isAnimated) StudioColors.AccentAmber else StudioColors.AccentCyan,
                    activeTrackColor = if (isAnimated) StudioColors.AccentAmber else StudioColors.BorderStrong,
                    inactiveTrackColor = StudioColors.BgDeep
                )
            )
        }
    }
}

@Composable
fun ColorSwatchRow(
    selectedHex: String,
    onSelectHex: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StudioSwatchPalette.forEach { hex ->
            val colorInt = OffscreenEffectsEngine.parseColorSafe(hex)
            val isSelected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(colorInt))
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) StudioColors.AccentAmber else StudioColors.BorderStrong,
                        shape = CircleShape
                    )
                    .clickable { onSelectHex(hex) }
            )
        }
    }
}

fun formatTimecode(frame: Int, fps: Int): String {
    val safeFps = fps.coerceAtLeast(1)
    val totalSeconds = frame / safeFps
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    val remFrames = frame % safeFps
    return String.format(Locale.US, "%02d:%02d:%02d", mins, secs, remFrames)
}
