package com.example.ui.panels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TransformEngine
import com.example.model.AnimatableProperty
import com.example.model.LayerBlendMode
import com.example.model.MotionLayer
import com.example.model.ShapeKind
import com.example.model.StrokeLineCap
import com.example.ui.components.CollapsibleInspectorCard
import com.example.ui.components.ColorSwatchRow
import com.example.ui.components.PrecisionPropertySlider
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlendModeInspectorCard(
    layer: MotionLayer,
    viewModel: StudioViewModel
) {
    CollapsibleInspectorCard(
        title = "Blend Mode",
        icon = Icons.Default.Layers,
        badgeText = layer.blendMode.label,
        isActive = layer.blendMode != LayerBlendMode.NORMAL,
        initiallyExpanded = true
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LayerBlendMode.entries.forEach { mode ->
                ToolPillButton(
                    label = mode.label,
                    selected = layer.blendMode == mode,
                    accentColor = StudioColors.AccentAmber,
                    onClick = { viewModel.setLayerBlendMode(layer.id, mode) },
                    testTagName = "blend_mode_${mode.name.lowercase()}"
                )
            }
        }
    }
}

@Composable
fun GlowEffectInspectorCard(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val frame = uiState.currentFrame.toFloat()
    val glow = layer.glowEffect
    CollapsibleInspectorCard(
        title = "Cinematic Glow",
        icon = Icons.Default.AutoAwesome,
        badgeText = if (glow.enabled) "ON" else null,
        accentColor = StudioColors.AccentAmber,
        toggleChecked = glow.enabled,
        onToggleChecked = { enabled ->
            viewModel.updateGlowEffect(layer.id) { it.copy(enabled = enabled) }
        },
        toggleTestTag = "switch_glow_effect"
    ) {
        FxAnimatableRow(layer, AnimatableProperty.GLOW_INTENSITY, 0f..200f, 65f, frame, uiState.currentFrame, viewModel)
        FxAnimatableRow(layer, AnimatableProperty.GLOW_RADIUS, 0f..80f, 18f, frame, uiState.currentFrame, viewModel)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ToolPillButton(
                label = "Use Layer Color",
                selected = glow.useLayerColor,
                accentColor = StudioColors.AccentAmber,
                onClick = { viewModel.updateGlowEffect(layer.id) { it.copy(useLayerColor = true) } },
                modifier = Modifier.weight(1f),
                testTagName = "glow_use_layer_color"
            )
            ToolPillButton(
                label = "Custom Tint",
                selected = !glow.useLayerColor,
                accentColor = StudioColors.AccentAmber,
                onClick = { viewModel.updateGlowEffect(layer.id) { it.copy(useLayerColor = false) } },
                modifier = Modifier.weight(1f),
                testTagName = "glow_use_custom_color"
            )
        }
        if (!glow.useLayerColor) {
            ColorSwatchRow(
                selectedHex = glow.colorHex,
                onSelectHex = { hex ->
                    viewModel.updateGlowEffect(layer.id) { it.copy(useLayerColor = false, colorHex = hex) }
                }
            )
        }
    }
}

@Composable
fun ShapeStrokeAndTrimCard(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val frame = uiState.currentFrame.toFloat()
    val trim = layer.trimPath

    CollapsibleInspectorCard(
        title = "Fill & Stroke",
        icon = Icons.Default.Draw,
        initiallyExpanded = true
    ) {
        if (layer.shapeKind != ShapeKind.LINE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolPillButton(
                    label = if (layer.fillEnabled) "Fill ON" else "Fill OFF",
                    selected = layer.fillEnabled,
                    onClick = { viewModel.updateLayer(layer.id) { it.copy(fillEnabled = !it.fillEnabled) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "shape_fill_toggle"
                )
                ToolPillButton(
                    label = if (layer.strokeWidth > 0f) "Stroke ${layer.strokeWidth.toInt()}px" else "No Stroke",
                    selected = layer.strokeWidth > 0f,
                    onClick = {
                        viewModel.updateLayer(layer.id) {
                            it.copy(strokeWidth = if (it.strokeWidth > 0f) 0f else 6f)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    testTagName = "shape_stroke_toggle"
                )
            }
            if (layer.fillEnabled) {
                Text("FILL COLOR", style = MaterialTheme.typography.titleSmall, color = StudioColors.TextMuted)
                ColorSwatchRow(
                    selectedHex = layer.fillColorHex,
                    onSelectHex = { hex -> viewModel.updateLayer(layer.id) { it.copy(fillColorHex = hex) } }
                )
            }
        } else {
            Text("LINE COLOR", style = MaterialTheme.typography.titleSmall, color = StudioColors.TextMuted)
            ColorSwatchRow(
                selectedHex = layer.fillColorHex,
                onSelectHex = { hex -> viewModel.updateLayer(layer.id) { it.copy(fillColorHex = hex) } }
            )
        }

        if (layer.shapeKind != ShapeKind.LINE) {
            PrecisionPropertySlider(
                label = "Stroke Width",
                value = layer.strokeWidth,
                valueRange = 0f..64f,
                unit = "px",
                decimals = 0,
                defaultValue = 0f,
                onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(strokeWidth = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            if (layer.strokeWidth > 0f) {
                Text("STROKE COLOR", style = MaterialTheme.typography.titleSmall, color = StudioColors.TextMuted)
                ColorSwatchRow(
                    selectedHex = layer.strokeColorHex,
                    onSelectHex = { hex -> viewModel.updateLayer(layer.id) { it.copy(strokeColorHex = hex) } }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StrokeLineCap.entries.forEach { cap ->
                ToolPillButton(
                    label = cap.label,
                    selected = layer.strokeLineCap == cap,
                    onClick = { viewModel.updateLayer(layer.id) { it.copy(strokeLineCap = cap) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "stroke_cap_${cap.name.lowercase()}"
                )
            }
        }
    }

    // Vector Trim Paths card (also accessible in FX tab)
    TrimPathEffectCard(layer = layer, uiState = uiState, viewModel = viewModel)
}

@Composable
fun TrimPathEffectCard(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val frame = uiState.currentFrame.toFloat()
    val trim = layer.trimPath
    CollapsibleInspectorCard(
        title = "Vector Trim Paths",
        icon = Icons.Default.Draw,
        badgeText = if (trim.enabled) "ON" else null,
        accentColor = StudioColors.AccentAmber,
        toggleChecked = trim.enabled,
        onToggleChecked = { enabled ->
            viewModel.updateTrimPath(layer.id) { it.copy(enabled = enabled) }
        },
        toggleTestTag = "switch_trim_paths"
    ) {
        FxAnimatableRow(layer, AnimatableProperty.TRIM_START, 0f..100f, 0f, frame, uiState.currentFrame, viewModel)
        FxAnimatableRow(layer, AnimatableProperty.TRIM_END, 0f..100f, 100f, frame, uiState.currentFrame, viewModel)
        FxAnimatableRow(layer, AnimatableProperty.TRIM_OFFSET, -360f..360f, 0f, frame, uiState.currentFrame, viewModel)
    }
}

@Composable
fun EchoEffectInspectorCard(
    layer: MotionLayer,
    viewModel: StudioViewModel
) {
    val echo = layer.echoEffect
    CollapsibleInspectorCard(
        title = "Echo / Motion Trails",
        icon = Icons.Default.BlurOn,
        badgeText = if (echo.enabled) "${echo.copies}x" else null,
        accentColor = StudioColors.AccentAmber,
        toggleChecked = echo.enabled,
        onToggleChecked = { enabled ->
            viewModel.updateEchoEffect(layer.id) { it.copy(enabled = enabled) }
        },
        toggleTestTag = "switch_echo_effect"
    ) {
        PrecisionPropertySlider(
            label = "Echo Copies",
            value = echo.copies.toFloat(),
            valueRange = 0f..10f,
            unit = "",
            decimals = 0,
            defaultValue = 3f,
            onValueChange = { viewModel.updateEchoEffect(layer.id, recordUndo = false) { c -> c.copy(copies = it.toInt()) } },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
        PrecisionPropertySlider(
            label = "Echo Delay",
            value = echo.delayFrames,
            valueRange = 0.5f..10f,
            unit = "f",
            decimals = 1,
            defaultValue = 2f,
            onValueChange = { viewModel.updateEchoEffect(layer.id, recordUndo = false) { c -> c.copy(delayFrames = it) } },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
        PrecisionPropertySlider(
            label = "Opacity Decay",
            value = echo.decay * 100f,
            valueRange = 10f..95f,
            unit = "%",
            decimals = 0,
            defaultValue = 65f,
            onValueChange = { viewModel.updateEchoEffect(layer.id, recordUndo = false) { c -> c.copy(decay = it / 100f) } },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
    }
}

@Composable
fun ShakeEffectInspectorCard(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val frame = uiState.currentFrame.toFloat()
    val shake = layer.shakeEffect
    CollapsibleInspectorCard(
        title = "Impact / Camera Shake",
        icon = Icons.Default.Vibration,
        badgeText = if (shake.enabled) "ON" else null,
        accentColor = StudioColors.AccentAmber,
        toggleChecked = shake.enabled,
        onToggleChecked = { enabled ->
            viewModel.updateShakeEffect(layer.id) { it.copy(enabled = enabled) }
        },
        toggleTestTag = "switch_shake_effect"
    ) {
        FxAnimatableRow(layer, AnimatableProperty.SHAKE_AMPLITUDE, 0f..200f, 12f, frame, uiState.currentFrame, viewModel)
        PrecisionPropertySlider(
            label = "Shake Frequency",
            value = shake.frequency,
            valueRange = 0.1f..30f,
            unit = "Hz",
            decimals = 1,
            defaultValue = 8f,
            onValueChange = { viewModel.updateShakeEffect(layer.id, recordUndo = false) { c -> c.copy(frequency = it) } },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
        FxAnimatableRow(layer, AnimatableProperty.SHAKE_ROTATION, 0f..45f, 2f, frame, uiState.currentFrame, viewModel)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Deterministic Seed: ${shake.seed}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = StudioColors.TextSecondary
            )
            ToolPillButton(
                label = "New Seed",
                icon = Icons.Default.Shuffle,
                selected = false,
                onClick = {
                    val nextSeed = Random.nextInt(1, 9999)
                    viewModel.updateShakeEffect(layer.id) { it.copy(seed = nextSeed) }
                },
                testTagName = "shake_new_seed"
            )
        }
    }
}

@Composable
private fun FxAnimatableRow(
    layer: MotionLayer,
    property: AnimatableProperty,
    range: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    frame: Float,
    currentFrameInt: Int,
    viewModel: StudioViewModel
) {
    val value = TransformEngine.evaluateProperty(layer, property, frame)
    val kfs = layer.tracks[property].orEmpty()
    PrecisionPropertySlider(
        label = property.label,
        value = value,
        valueRange = range,
        unit = property.unit,
        defaultValue = defaultValue,
        isAnimated = kfs.isNotEmpty(),
        hasKeyframeAtCurrentFrame = kfs.any { it.frame == currentFrameInt },
        onToggleStopwatch = { viewModel.togglePropertyStopwatch(layer.id, property) },
        onToggleKeyframe = { viewModel.toggleKeyframeAtCurrentFrame(layer.id, property) },
        onValueChange = { viewModel.setPropertyValueAtCurrentFrame(layer.id, property, it, recordUndo = false) },
        onDragStart = { viewModel.beginContinuousEdit() },
        onDragEnd = { viewModel.endContinuousEdit() }
    )
}
