package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BurstMode
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TransformEngine
import com.example.model.AnimatableProperty
import com.example.model.LayerBlendMode
import com.example.model.LayerType
import com.example.model.MotionLayer
import com.example.model.ShapeKind
import com.example.model.StrokeLineCap
import com.example.ui.components.ColorSwatchRow
import com.example.ui.components.PrecisionPropertySlider
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.random.Random

/**
 * Modular Cinematic Pro FX Inspector cards:
 * 1. Layer Blend Mode selector (Normal / Add / Screen / Multiply / Overlay)
 * 2. Shape Stroke & Vector Trim Paths card
 * 3. Keyframeable Cinematic Glow / Bloom card
 * 4. Deterministic Echo / Motion Trails card
 * 5. Deterministic Impact / Camera Shake card (supported on Null, Text, and Shape layers)
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlendModeInspectorCard(
    layer: MotionLayer,
    viewModel: StudioViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (layer.blendMode != LayerBlendMode.NORMAL) StudioColors.AccentAmber.copy(alpha = 0.65f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Layers, contentDescription = null, tint = StudioColors.AccentAmber, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Blend Mode", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
            Text(
                text = layer.blendMode.label.uppercase(),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = if (layer.blendMode != LayerBlendMode.NORMAL) StudioColors.AccentAmber else StudioColors.TextMuted
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
fun ShapeStrokeAndTrimCard(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val frame = uiState.currentFrame.toFloat()

    // Fill & Stroke Controls Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (layer.shapeKind != ShapeKind.LINE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Fill Enabled", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
                Switch(
                    checked = layer.fillEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateLayer(layer.id) { it.copy(fillEnabled = enabled) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StudioColors.BgDeep,
                        checkedTrackColor = StudioColors.AccentAmber
                    ),
                    modifier = Modifier.testTag("switch_shape_fill")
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
                selectedHex = if (layer.strokeWidth > 0.1f) layer.strokeColorHex else layer.fillColorHex,
                onSelectHex = { hex ->
                    viewModel.updateLayer(layer.id) {
                        it.copy(fillColorHex = hex, strokeColorHex = hex)
                    }
                }
            )
        }

        PrecisionPropertySlider(
            label = "Stroke Width",
            value = layer.strokeWidth,
            valueRange = 0f..36f,
            unit = "px",
            decimals = 1,
            onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(strokeWidth = it) } },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )

        if (layer.shapeKind != ShapeKind.LINE && layer.strokeWidth > 0.1f) {
            Text("STROKE COLOR", style = MaterialTheme.typography.titleSmall, color = StudioColors.TextMuted)
            ColorSwatchRow(
                selectedHex = layer.strokeColorHex,
                onSelectHex = { hex -> viewModel.updateLayer(layer.id) { it.copy(strokeColorHex = hex) } }
            )
        }

        Text("LINE CAP", style = MaterialTheme.typography.titleSmall, color = StudioColors.TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            StrokeLineCap.entries.forEach { cap ->
                ToolPillButton(
                    label = cap.label,
                    selected = layer.strokeLineCap == cap,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.updateLayer(layer.id) { it.copy(strokeLineCap = cap) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "line_cap_${cap.name.lowercase()}"
                )
            }
        }
    }

    // Vector Trim Paths Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (layer.trimPath.enabled) StudioColors.AccentCyan.copy(alpha = 0.7f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Timeline, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Vector Trim Paths", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
            Switch(
                checked = layer.trimPath.enabled,
                onCheckedChange = { enabled ->
                    viewModel.updateTrimPath(layer.id) { it.copy(enabled = enabled) }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentCyan
                ),
                modifier = Modifier.testTag("switch_trim_paths")
            )
        }

        if (layer.trimPath.enabled) {
            FxAnimatableSliderRow(layer, AnimatableProperty.TRIM_START, 0f..100f, frame, uiState.currentFrame, viewModel)
            FxAnimatableSliderRow(layer, AnimatableProperty.TRIM_END, 0f..100f, frame, uiState.currentFrame, viewModel)
            FxAnimatableSliderRow(layer, AnimatableProperty.TRIM_OFFSET, -360f..360f, frame, uiState.currentFrame, viewModel)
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (glow.enabled) StudioColors.AccentAmber.copy(alpha = 0.7f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Flare, contentDescription = null, tint = StudioColors.AccentAmber, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cinematic Glow / Bloom", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
            Switch(
                checked = glow.enabled,
                onCheckedChange = { enabled ->
                    viewModel.updateGlowEffect(layer.id) { it.copy(enabled = enabled) }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentAmber
                ),
                modifier = Modifier.testTag("switch_glow_effect")
            )
        }

        if (glow.enabled) {
            FxAnimatableSliderRow(layer, AnimatableProperty.GLOW_INTENSITY, 0f..200f, frame, uiState.currentFrame, viewModel)
            FxAnimatableSliderRow(layer, AnimatableProperty.GLOW_RADIUS, 0f..80f, frame, uiState.currentFrame, viewModel)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ToolPillButton(
                    label = "Layer Color",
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
                    onSelectHex = { hex -> viewModel.updateGlowEffect(layer.id) { it.copy(colorHex = hex) } }
                )
            }
        }
    }
}

@Composable
fun EchoEffectInspectorCard(
    layer: MotionLayer,
    viewModel: StudioViewModel
) {
    val echo = layer.echoEffect

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (echo.enabled && echo.copies > 0) StudioColors.AccentCyan.copy(alpha = 0.7f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BurstMode, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Echo / Motion Trails", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
            Switch(
                checked = echo.enabled,
                onCheckedChange = { enabled ->
                    viewModel.updateEchoEffect(layer.id) { it.copy(enabled = enabled) }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentCyan
                ),
                modifier = Modifier.testTag("switch_echo_effect")
            )
        }

        if (echo.enabled) {
            PrecisionPropertySlider(
                label = "Echo Copies",
                value = echo.copies.toFloat(),
                valueRange = 0f..10f,
                unit = "",
                decimals = 0,
                onValueChange = { viewModel.updateEchoEffect(layer.id, recordUndo = false) { c -> c.copy(copies = it.toInt()) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            PrecisionPropertySlider(
                label = "Delay Frames",
                value = echo.delayFrames,
                valueRange = 0.5f..10f,
                unit = "f",
                decimals = 1,
                onValueChange = { viewModel.updateEchoEffect(layer.id, recordUndo = false) { c -> c.copy(delayFrames = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            PrecisionPropertySlider(
                label = "Opacity Decay",
                value = echo.decay,
                valueRange = 0.1f..0.95f,
                unit = "",
                decimals = 2,
                onValueChange = { viewModel.updateEchoEffect(layer.id, recordUndo = false) { c -> c.copy(decay = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ToolPillButton(
                    label = "Original Color",
                    selected = !echo.useTint,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.updateEchoEffect(layer.id) { it.copy(useTint = false) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "echo_tint_off"
                )
                ToolPillButton(
                    label = "Trail Tint",
                    selected = echo.useTint,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.updateEchoEffect(layer.id) { it.copy(useTint = true) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "echo_tint_on"
                )
            }
            if (echo.useTint) {
                ColorSwatchRow(
                    selectedHex = echo.tintColorHex,
                    onSelectHex = { hex -> viewModel.updateEchoEffect(layer.id) { it.copy(tintColorHex = hex) } }
                )
            }
        }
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (shake.enabled) StudioColors.AccentAmber.copy(alpha = 0.7f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Vibration, contentDescription = null, tint = StudioColors.AccentAmber, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (layer.type == LayerType.NULL) "Camera / Impact Shake" else "Impact Shake",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioColors.TextPrimary
                )
            }
            Switch(
                checked = shake.enabled,
                onCheckedChange = { enabled ->
                    viewModel.updateShakeEffect(layer.id) { it.copy(enabled = enabled) }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentAmber
                ),
                modifier = Modifier.testTag("switch_shake_effect")
            )
        }

        if (layer.type == LayerType.NULL) {
            Text(
                text = "Deterministic camera shake applied here cascades smoothly to all parented child layers.",
                style = MaterialTheme.typography.bodySmall,
                color = StudioColors.TextMuted
            )
        }

        if (shake.enabled) {
            FxAnimatableSliderRow(layer, AnimatableProperty.SHAKE_AMPLITUDE, 0f..200f, frame, uiState.currentFrame, viewModel)
            PrecisionPropertySlider(
                label = "Frequency",
                value = shake.frequency,
                valueRange = 0.5f..30f,
                unit = "Hz",
                decimals = 1,
                onValueChange = { viewModel.updateShakeEffect(layer.id, recordUndo = false) { c -> c.copy(frequency = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            FxAnimatableSliderRow(layer, AnimatableProperty.SHAKE_ROTATION, 0f..45f, frame, uiState.currentFrame, viewModel)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Noise Seed: ${shake.seed}",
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
                    testTagName = "shake_new_seed_btn"
                )
            }
        }
    }
}

@Composable
private fun FxAnimatableSliderRow(
    layer: MotionLayer,
    property: AnimatableProperty,
    range: ClosedFloatingPointRange<Float>,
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
        isAnimated = kfs.isNotEmpty(),
        hasKeyframeAtCurrentFrame = kfs.any { it.frame == currentFrameInt },
        onToggleStopwatch = { viewModel.togglePropertyStopwatch(layer.id, property) },
        onToggleKeyframe = { viewModel.toggleKeyframeAtCurrentFrame(layer.id, property) },
        onValueChange = { viewModel.setPropertyValueAtCurrentFrame(layer.id, property, it, recordUndo = false) },
        onDragStart = { viewModel.beginContinuousEdit() },
        onDragEnd = { viewModel.endContinuousEdit() }
    )
}
