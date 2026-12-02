package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import java.util.Locale
import kotlin.math.roundToInt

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
    val bg = if (selected) accentColor.copy(alpha = 0.16f) else StudioColors.SurfaceControl
    val borderColor = if (selected) accentColor.copy(alpha = 0.85f) else StudioColors.BorderSubtle
    val fg = if (selected) accentColor else StudioColors.TextSecondary

    Row(
        modifier = modifier
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            if (label.isNotEmpty()) Spacer(Modifier.width(6.dp))
        }
        if (label.isNotEmpty()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) StudioColors.TextPrimary else fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    val bg = if (selected) accentColor.copy(alpha = 0.16f) else StudioColors.SurfaceControl
    val border = if (selected) accentColor.copy(alpha = 0.85f) else StudioColors.BorderSubtle
    val tint = if (selected) accentColor else StudioColors.TextSecondary

    Box(
        modifier = modifier
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

/**
 * Reusable cinema-dark segmented pill control for Top Bar Stage Modes and Timeline Tracks/Speed Graph.
 */
@Composable
fun <T> SegmentedPillBar(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    iconProvider: ((T) -> ImageVector?)? = null,
    testTagPrefix: String? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(10.dp))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEach { item ->
            val selected = item == selectedItem
            val label = labelProvider(item)
            val icon = iconProvider?.invoke(item)
            val bg = if (selected) StudioColors.SurfaceElevated else Color.Transparent
            val border = if (selected) StudioColors.AccentAmber.copy(alpha = 0.8f) else Color.Transparent
            val fg = if (selected) StudioColors.AccentAmber else StudioColors.TextSecondary

            Row(
                modifier = Modifier
                    .then(
                        if (testTagPrefix != null) {
                            Modifier.testTag("${testTagPrefix}_${label.lowercase().replace(" ", "_")}")
                        } else Modifier
                    )
                    .clip(RoundedCornerShape(7.dp))
                    .background(bg)
                    .border(1.dp, border, RoundedCornerShape(7.dp))
                    .clickable(role = Role.Tab) { onSelect(item) }
                    .heightIn(min = 34.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) StudioColors.TextPrimary else fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PanelSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.SurfacePanel)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = StudioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        trailing?.invoke()
    }
}

/**
 * Clean collapsible card used across Edit, FX, and Mask docked panels with generous 12-16dp padding.
 */
@Composable
fun CollapsibleInspectorCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badgeText: String? = null,
    accentColor: Color = StudioColors.AccentAmber,
    isActive: Boolean = false,
    initiallyExpanded: Boolean = true,
    toggleChecked: Boolean? = null,
    onToggleChecked: ((Boolean) -> Unit)? = null,
    toggleTestTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember(title, toggleChecked != null) {
        mutableStateOf(if (toggleChecked != null) toggleChecked else initiallyExpanded)
    }

    val cardBorder = if (isActive || toggleChecked == true) {
        accentColor.copy(alpha = 0.55f)
    } else {
        StudioColors.BorderSubtle
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded }
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isActive || toggleChecked == true) accentColor else StudioColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!badgeText.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = badgeText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (isActive || toggleChecked == true) accentColor else StudioColors.TextMuted,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioColors.BgDeep)
                            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (toggleChecked != null && onToggleChecked != null) {
                    Switch(
                        checked = toggleChecked,
                        onCheckedChange = { next ->
                            onToggleChecked(next)
                            if (next) expanded = true
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StudioColors.BgDeep,
                            checkedTrackColor = accentColor,
                            uncheckedThumbColor = StudioColors.TextSecondary,
                            uncheckedTrackColor = StudioColors.BgDeep,
                            uncheckedBorderColor = StudioColors.BorderStrong
                        ),
                        modifier = if (toggleTestTag != null) Modifier.testTag(toggleTestTag) else Modifier
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = StudioColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded && (toggleChecked == null || toggleChecked),
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

/**
 * Pro NLE Scrubbable Numeric Pill:
 * - Horizontal drag smoothly scrubs the numeric value
 * - Single tap opens a clean numeric keypad dialog for exact entry
 * - Double tap resets to [defaultValue] (when provided)
 */
@Composable
fun ScrubbableNumericPill(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    unit: String = "",
    decimals: Int = 1,
    defaultValue: Float? = null,
    enabled: Boolean = true,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    testTagName: String? = null
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var showKeypadDialog by remember { mutableStateOf(false) }
    var scrubAccumulator by remember { mutableFloatStateOf(value) }

    val latestValue by rememberUpdatedState(value)
    val latestRange by rememberUpdatedState(valueRange)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnStart by rememberUpdatedState(onDragStart)
    val latestOnEnd by rememberUpdatedState(onDragEnd)

    val formatted = remember(value, decimals, unit) {
        if (decimals == 0) "${value.roundToInt()}$unit"
        else String.format(Locale.US, "%.${decimals}f%s", value, unit)
    }

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .heightIn(min = 40.dp)
            .widthIn(min = 96.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) StudioColors.BgDeep else StudioColors.SurfaceControl.copy(alpha = 0.5f))
            .border(
                width = 1.dp,
                color = when {
                    !enabled -> StudioColors.BorderSubtle
                    isScrubbing -> StudioColors.AccentAmber
                    else -> StudioColors.BorderStrong
                },
                shape = RoundedCornerShape(8.dp)
            )
            .pointerInput(enabled, defaultValue) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { showKeypadDialog = true },
                    onDoubleTap = {
                        if (defaultValue != null) {
                            latestOnStart()
                            latestOnChange(defaultValue.coerceIn(latestRange.start, latestRange.endInclusive))
                            latestOnEnd()
                        }
                    }
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        isScrubbing = true
                        scrubAccumulator = latestValue
                        latestOnStart()
                    },
                    onDragEnd = {
                        isScrubbing = false
                        latestOnEnd()
                    },
                    onDragCancel = {
                        isScrubbing = false
                        latestOnEnd()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val rangeSpan = (latestRange.endInclusive - latestRange.start).coerceAtLeast(1f)
                        val sensitivity = (rangeSpan / 260f).coerceIn(0.02f, 6f)
                        scrubAccumulator = (scrubAccumulator + dragAmount * sensitivity)
                            .coerceIn(latestRange.start, latestRange.endInclusive)
                        val quantized = if (decimals == 0) scrubAccumulator.roundToInt().toFloat() else scrubAccumulator
                        latestOnChange(quantized)
                    }
                )
            }
            .semantics {
                contentDescription = "$label $formatted. Drag horizontally to scrub, tap to edit, double tap to reset."
            }
    ) {
        // Subtle proportional fill bar along the bottom edge for instant visual feedback
        if (enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(if (isScrubbing) StudioColors.AccentAmber else StudioColors.AccentAmber.copy(alpha = 0.55f))
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "‹",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = if (enabled) StudioColors.TextMuted else Color.Transparent
            )
            Text(
                text = formatted,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (isScrubbing) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                color = when {
                    !enabled -> StudioColors.TextMuted
                    isScrubbing -> StudioColors.AccentAmber
                    else -> StudioColors.TextPrimary
                },
                maxLines = 1
            )
            Text(
                text = "›",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = if (enabled) StudioColors.TextMuted else Color.Transparent
            )
        }
    }

    if (showKeypadDialog) {
        var textInput by remember(value) {
            mutableStateOf(
                if (decimals == 0) value.roundToInt().toString()
                else String.format(Locale.US, "%.${decimals}f", value)
            )
        }
        val commitValue = {
            val parsed = textInput.trim().toFloatOrNull()
            if (parsed != null) {
                onDragStart()
                onValueChange(parsed.coerceIn(valueRange.start, valueRange.endInclusive))
                onDragEnd()
            }
            showKeypadDialog = false
        }
        AlertDialog(
            onDismissRequest = { showKeypadDialog = false },
            containerColor = StudioColors.SurfaceElevated,
            titleContentColor = StudioColors.TextPrimary,
            textContentColor = StudioColors.TextSecondary,
            shape = RoundedCornerShape(14.dp),
            title = {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        singleLine = true,
                        suffix = if (unit.isNotEmpty()) {
                            { Text(unit, fontFamily = JetBrainsMonoFontFamily, color = StudioColors.TextMuted) }
                        } else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { commitValue() }),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioColors.TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.AccentAmber,
                            unfocusedBorderColor = StudioColors.BorderStrong,
                            focusedContainerColor = StudioColors.BgDeep,
                            unfocusedContainerColor = StudioColors.BgDeep
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Range: ${valueRange.start.roundToInt()}$unit to ${valueRange.endInclusive.roundToInt()}$unit" +
                            if (defaultValue != null) "  ·  Double-tap pill to reset (${defaultValue.roundToInt()}$unit)" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.TextMuted
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = commitValue) {
                    Text("Apply", color = StudioColors.AccentAmber, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (defaultValue != null) {
                        TextButton(
                            onClick = {
                                onDragStart()
                                onValueChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                                onDragEnd()
                                showKeypadDialog = false
                            }
                        ) {
                            Text("Reset", color = StudioColors.TextSecondary)
                        }
                    }
                    TextButton(onClick = { showKeypadDialog = false }) {
                        Text("Cancel", color = StudioColors.TextMuted)
                    }
                }
            }
        )
    }
}

/**
 * Spacious Pro NLE Inspector Property Row:
 * Left: Crisp label (plus optional badge)
 * Center-Right: Scrubbable Numeric Pill (horizontal drag scrub, tap to type, double-tap to reset)
 * Far Right: Dedicated 44dp touch-target Keyframe Diamond button (never overlaps scrubbing!)
 */
@Composable
fun PrecisionPropertySlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    unit: String = "",
    decimals: Int = 1,
    defaultValue: Float? = null,
    enabled: Boolean = true,
    disabledBadge: String? = null,
    isAnimated: Boolean = false,
    hasKeyframeAtCurrentFrame: Boolean = false,
    onToggleStopwatch: (() -> Unit)? = null,
    onToggleKeyframe: (() -> Unit)? = null,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) StudioColors.TextPrimary else StudioColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (disabledBadge != null) {
                Text(
                    text = disabledBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioColors.AccentAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ScrubbableNumericPill(
            label = label,
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            unit = unit,
            decimals = decimals,
            defaultValue = defaultValue,
            enabled = enabled,
            onDragStart = onDragStart,
            onDragEnd = onDragEnd,
            modifier = Modifier.width(114.dp)
        )

        if (onToggleKeyframe != null || onToggleStopwatch != null) {
            val kfAction = onToggleKeyframe ?: onToggleStopwatch!!
            val activeColor = when {
                hasKeyframeAtCurrentFrame -> StudioColors.AccentAmber
                isAnimated -> StudioColors.AccentAmber.copy(alpha = 0.65f)
                else -> StudioColors.TextMuted
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (hasKeyframeAtCurrentFrame) StudioColors.AccentAmberMuted
                        else Color.Transparent
                    )
                    .border(
                        1.dp,
                        if (hasKeyframeAtCurrentFrame) StudioColors.AccentAmber.copy(alpha = 0.7f)
                        else StudioColors.BorderSubtle,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable(enabled = enabled, role = Role.Button, onClick = kfAction)
                    .semantics {
                        contentDescription = if (hasKeyframeAtCurrentFrame) {
                            "Remove $label keyframe"
                        } else {
                            "Add $label keyframe"
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(13.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension * 0.44f
                    val diamond = Path().apply {
                        moveTo(cx, cy - r)
                        lineTo(cx + r, cy)
                        lineTo(cx, cy + r)
                        lineTo(cx - r, cy)
                        close()
                    }
                    if (hasKeyframeAtCurrentFrame) {
                        drawPath(diamond, color = StudioColors.AccentAmber)
                    } else {
                        drawPath(
                            diamond,
                            color = activeColor,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ColorSwatchRow(
    selectedHex: String,
    onSelectHex: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val swatches = listOf(
        "#ECEDF0",
        "#F5A623",
        "#38BDF8",
        "#EF4444",
        "#10B981",
        "#A78BFA",
        "#F472B6",
        "#090A0D"
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { hex ->
            val color = Color(android.graphics.Color.parseColor(hex))
            val selected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) StudioColors.AccentAmber else StudioColors.BorderStrong,
                        shape = CircleShape
                    )
                    .clickable(role = Role.Button) { onSelectHex(hex) }
                    .semantics { contentDescription = "Color $hex" }
            )
        }
    }
}
