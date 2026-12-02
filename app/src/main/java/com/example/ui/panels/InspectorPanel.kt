package com.example.ui.panels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Rotate90DegreesCcw
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ArabicTextEngine
import com.example.engine.SpatialPathEngine
import com.example.engine.TransformEngine
import com.example.model.AnimatableProperty
import com.example.model.CustomFontRepository
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.ShapeKind
import com.example.model.StudioFont
import com.example.model.TextAlignMode
import com.example.model.TextDirectionMode
import com.example.ui.components.CollapsibleInspectorCard
import com.example.ui.components.ColorSwatchRow
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.PanelSectionHeader
import com.example.ui.components.PrecisionPropertySlider
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.AlexandriaFontFamily
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MontserratFontFamily
import com.example.ui.theme.StudioColors
import com.example.ui.theme.TajawalFontFamily
import com.example.viewmodel.AlignCanvasTarget
import com.example.viewmodel.ParentEdgeSnap
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.random.Random

/**
 * Rail Tab: EDIT (Text styling, Font picker, Shape geometry, Transform X/Y/Scale/Rot/Opacity, Parenting, Layout, Path)
 */
@Composable
fun EditInspectorPanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    InspectorShell(
        title = "Edit",
        layer = uiState.selectedLayer,
        onClose = onClose,
        testTagName = "edit_inspector_panel",
        modifier = modifier
    ) { layer ->
        EditContentCards(layer, uiState, viewModel)
        TransformCards(layer, uiState, viewModel)
    }
}

/**
 * Rail Tab: FX (Blend Mode, Glow, Trim Paths, Slice, Shatter, Echo, Shake)
 */
@Composable
fun FxInspectorPanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    InspectorShell(
        title = "FX",
        layer = uiState.selectedLayer,
        onClose = onClose,
        testTagName = "fx_inspector_panel",
        modifier = modifier
    ) { layer ->
        val frame = uiState.currentFrame.toFloat()

        if (layer.type == LayerType.NULL) {
            ShakeEffectInspectorCard(layer = layer, uiState = uiState, viewModel = viewModel)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioColors.SurfaceElevated)
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "Blend Modes, Glow, Trim Paths, Slice, Shatter, and Echo apply to Text and Shape layers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextMuted
                )
            }
            return@InspectorShell
        }

        BlendModeInspectorCard(layer = layer, viewModel = viewModel)
        GlowEffectInspectorCard(layer = layer, uiState = uiState, viewModel = viewModel)

        if (layer.type == LayerType.SHAPE) {
            TrimPathEffectCard(layer = layer, uiState = uiState, viewModel = viewModel)
        }

        // Slice / Cut Effect
        CollapsibleInspectorCard(
            title = "Slice / Cut",
            icon = Icons.Default.ContentCut,
            badgeText = if (layer.sliceEffect.enabled) "ON" else null,
            accentColor = StudioColors.AccentAmber,
            toggleChecked = layer.sliceEffect.enabled,
            onToggleChecked = { enabled ->
                viewModel.updateSliceEffect(layer.id) { it.copy(enabled = enabled) }
            },
            toggleTestTag = "switch_slice_effect"
        ) {
            PrecisionPropertySlider(
                label = "Cut Angle",
                value = layer.sliceEffect.cutAngleDeg,
                valueRange = 0f..360f,
                unit = "°",
                decimals = 0,
                defaultValue = 18f,
                onValueChange = { viewModel.updateSliceEffect(layer.id, recordUndo = false) { c -> c.copy(cutAngleDeg = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            PrecisionPropertySlider(
                label = "Cut Offset",
                value = layer.sliceEffect.cutOffset,
                valueRange = -160f..160f,
                unit = "px",
                decimals = 0,
                defaultValue = 0f,
                onValueChange = { viewModel.updateSliceEffect(layer.id, recordUndo = false) { c -> c.copy(cutOffset = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            AnimatableSliderRow(layer, AnimatableProperty.SLICE_SPLIT_DISTANCE, 0f..220f, 0f, frame, uiState.currentFrame, viewModel)
            AnimatableSliderRow(layer, AnimatableProperty.SLICE_SLIDE_OFFSET, -240f..240f, 0f, frame, uiState.currentFrame, viewModel)
        }

        // Voronoi Shatter Effect
        CollapsibleInspectorCard(
            title = "Voronoi Shatter",
            icon = Icons.Default.AutoAwesomeMosaic,
            badgeText = if (layer.shatterEffect.enabled) "ON" else null,
            accentColor = StudioColors.AccentAmber,
            toggleChecked = layer.shatterEffect.enabled,
            onToggleChecked = { enabled ->
                viewModel.updateShatterEffect(layer.id) { it.copy(enabled = enabled) }
            },
            toggleTestTag = "switch_shatter_effect"
        ) {
            AnimatableSliderRow(layer, AnimatableProperty.SHATTER_PROGRESS, 0f..100f, 0f, frame, uiState.currentFrame, viewModel)

            PrecisionPropertySlider(
                label = "Shard Count",
                value = layer.shatterEffect.shardCount.toFloat(),
                valueRange = 4f..36f,
                unit = "",
                decimals = 0,
                defaultValue = 16f,
                onValueChange = { viewModel.updateShatterEffect(layer.id, recordUndo = false) { c -> c.copy(shardCount = it.toInt()) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Random Seed: ${layer.shatterEffect.seed}",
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
                        viewModel.updateShatterEffect(layer.id) { it.copy(seed = nextSeed) }
                    }
                )
            }

            PrecisionPropertySlider(
                label = "Force Direction",
                value = layer.shatterEffect.forceAngleDeg,
                valueRange = -180f..180f,
                unit = "°",
                decimals = 0,
                defaultValue = -45f,
                onValueChange = { viewModel.updateShatterEffect(layer.id, recordUndo = false) { c -> c.copy(forceAngleDeg = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            PrecisionPropertySlider(
                label = "Force Strength",
                value = layer.shatterEffect.forceStrength,
                valueRange = 0f..550f,
                unit = "px",
                decimals = 0,
                defaultValue = 220f,
                onValueChange = { viewModel.updateShatterEffect(layer.id, recordUndo = false) { c -> c.copy(forceStrength = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            PrecisionPropertySlider(
                label = "Gravity",
                value = layer.shatterEffect.gravity,
                valueRange = -300f..600f,
                unit = "px",
                decimals = 0,
                defaultValue = 160f,
                onValueChange = { viewModel.updateShatterEffect(layer.id, recordUndo = false) { c -> c.copy(gravity = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            PrecisionPropertySlider(
                label = "Rotation Spread",
                value = layer.shatterEffect.rotationSpread,
                valueRange = 0f..720f,
                unit = "°",
                decimals = 0,
                defaultValue = 180f,
                onValueChange = { viewModel.updateShatterEffect(layer.id, recordUndo = false) { c -> c.copy(rotationSpread = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
        }

        EchoEffectInspectorCard(layer = layer, viewModel = viewModel)
        ShakeEffectInspectorCard(layer = layer, uiState = uiState, viewModel = viewModel)
    }
}

/**
 * Rail Tab: MASK (Built-in Mask Box & Shape Track Matte controls)
 */
@Composable
fun MaskInspectorPanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    InspectorShell(
        title = "Mask",
        layer = uiState.selectedLayer,
        onClose = onClose,
        testTagName = "mask_inspector_panel",
        modifier = modifier
    ) { layer ->
        if (layer.type == LayerType.NULL) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioColors.SurfaceElevated)
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "Masks and Track Mattes apply to Text and Shape layers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextMuted
                )
            }
            return@InspectorShell
        }

        val frame = uiState.currentFrame.toFloat()
        val maskCfg = layer.mask
        val shapeCandidates = remember(uiState.project.layers, layer.id) {
            uiState.project.layers.filter { it.id != layer.id && it.type == LayerType.SHAPE }
        }
        var matteMenuOpen by remember { mutableStateOf(false) }

        CollapsibleInspectorCard(
            title = "Clip Mask & Track Matte",
            icon = Icons.Default.CropFree,
            badgeText = maskCfg.mode.label,
            isActive = maskCfg.mode != MaskMode.NONE,
            initiallyExpanded = true
        ) {
            // Clean 2x2 mode grid
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ToolPillButton(
                    label = MaskMode.NONE.label,
                    selected = maskCfg.mode == MaskMode.NONE,
                    onClick = { viewModel.setMaskMode(context, layer.id, MaskMode.NONE) },
                    modifier = Modifier.weight(1f),
                    testTagName = "mask_mode_none"
                )
                ToolPillButton(
                    label = MaskMode.BOX_WIPE.label,
                    selected = maskCfg.mode == MaskMode.BOX_WIPE,
                    onClick = { viewModel.setMaskMode(context, layer.id, MaskMode.BOX_WIPE) },
                    modifier = Modifier.weight(1f),
                    testTagName = "mask_mode_box"
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ToolPillButton(
                    label = MaskMode.ALPHA_MATTE.label,
                    selected = maskCfg.mode == MaskMode.ALPHA_MATTE,
                    onClick = { viewModel.setMaskMode(context, layer.id, MaskMode.ALPHA_MATTE) },
                    modifier = Modifier.weight(1f),
                    testTagName = "mask_mode_alpha"
                )
                ToolPillButton(
                    label = MaskMode.ALPHA_INVERTED_MATTE.label,
                    selected = maskCfg.mode == MaskMode.ALPHA_INVERTED_MATTE,
                    onClick = { viewModel.setMaskMode(context, layer.id, MaskMode.ALPHA_INVERTED_MATTE) },
                    modifier = Modifier.weight(1f),
                    testTagName = "mask_mode_alpha_inv"
                )
            }

            when (maskCfg.mode) {
                MaskMode.BOX_WIPE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ToolPillButton(
                            label = if (uiState.activeTool == StageTool.MASK) "Editing Mask" else "Edit on Stage",
                            icon = Icons.Default.CropFree,
                            selected = uiState.activeTool == StageTool.MASK,
                            onClick = { viewModel.toggleMaskEditTool() },
                            testTagName = "edit_mask_stage_button"
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Invert", style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextSecondary)
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = maskCfg.invert,
                                onCheckedChange = { inv ->
                                    viewModel.updateMaskConfig(layer.id) { it.copy(invert = inv) }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StudioColors.BgDeep,
                                    checkedTrackColor = StudioColors.AccentAmber
                                ),
                                modifier = Modifier.testTag("switch_mask_invert")
                            )
                        }
                    }

                    val compW = uiState.project.composition.width.toFloat()
                    val compH = uiState.project.composition.height.toFloat()
                    AnimatableSliderRow(layer, AnimatableProperty.MASK_X, -compW * 0.5f..compW * 1.5f, compW * 0.5f, frame, uiState.currentFrame, viewModel)
                    AnimatableSliderRow(layer, AnimatableProperty.MASK_Y, -compH * 0.5f..compH * 1.5f, compH * 0.5f, frame, uiState.currentFrame, viewModel)
                    AnimatableSliderRow(layer, AnimatableProperty.MASK_WIDTH, 16f..1600f, 400f, frame, uiState.currentFrame, viewModel)
                    AnimatableSliderRow(layer, AnimatableProperty.MASK_HEIGHT, 16f..1200f, 200f, frame, uiState.currentFrame, viewModel)
                    AnimatableSliderRow(layer, AnimatableProperty.MASK_ROTATION, -180f..180f, 0f, frame, uiState.currentFrame, viewModel)
                    AnimatableSliderRow(layer, AnimatableProperty.MASK_FEATHER, 0f..80f, 0f, frame, uiState.currentFrame, viewModel)
                }

                MaskMode.ALPHA_MATTE, MaskMode.ALPHA_INVERTED_MATTE -> {
                    val activeSourceName = shapeCandidates.firstOrNull { it.id == maskCfg.trackMatteLayerId }?.name
                        ?: "Select Shape Layer"
                    Box {
                        ToolPillButton(
                            label = "Matte: $activeSourceName",
                            icon = Icons.Default.Layers,
                            selected = maskCfg.trackMatteLayerId != null,
                            onClick = { matteMenuOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "track_matte_source_selector"
                        )
                        DropdownMenu(
                            expanded = matteMenuOpen,
                            onDismissRequest = { matteMenuOpen = false },
                            modifier = Modifier
                                .background(StudioColors.SurfaceElevated)
                                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(10.dp))
                        ) {
                            if (shapeCandidates.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No Shape layers available", color = StudioColors.TextMuted, fontSize = 12.sp) },
                                    onClick = { matteMenuOpen = false }
                                )
                            } else {
                                shapeCandidates.forEach { shape ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${shape.name} (${shape.shapeKind.label})",
                                                color = if (shape.id == maskCfg.trackMatteLayerId) StudioColors.AccentAmber else StudioColors.TextPrimary,
                                                fontSize = 12.sp
                                            )
                                        },
                                        onClick = {
                                            matteMenuOpen = false
                                            viewModel.setTrackMatteSource(layer.id, shape.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "The chosen Shape layer is automatically hidden from direct render and drives this layer's ${maskCfg.mode.label}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.TextMuted
                    )
                }

                MaskMode.NONE -> {
                    Text(
                        text = "Choose Mask Box for an interactive keyframeable wipe, or Alpha Matte to reveal through any animated Shape layer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun InspectorShell(
    title: String,
    layer: MotionLayer?,
    onClose: (() -> Unit)?,
    testTagName: String,
    modifier: Modifier = Modifier,
    content: @Composable (MotionLayer) -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .testTag(testTagName)
    ) {
        PanelSectionHeader(
            title = title,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (layer != null) {
                        Text(
                            text = layer.name.take(18),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = StudioColors.AccentAmber,
                            maxLines = 1
                        )
                    }
                    if (onClose != null) {
                        CompactIconToggle(
                            icon = Icons.Default.Close,
                            contentDescription = "Close $title panel",
                            selected = false,
                            onClick = onClose,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        )

        HorizontalDivider(color = StudioColors.BorderSubtle)

        if (layer == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tap a layer on the Canvas or open Layers to inspect its properties.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioColors.TextMuted
                )
            }
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content(layer)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditContentCards(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val frame = uiState.currentFrame.toFloat()

    when (layer.type) {
        LayerType.TEXT -> {
            val isArabic = ArabicTextEngine.containsArabic(layer.text)
            val effectiveRtl = ArabicTextEngine.isEffectivelyRtl(layer.text, layer.textDirection)
            val wordCount = remember(layer.text) { Regex("\\S+").findAll(layer.text).count() }

            val fontImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importCustomFont(context, uri, applyToLayerId = layer.id)
                }
            }

            val activeComposeFontFamily = remember(layer.font, layer.customFontId, uiState.importedFonts) {
                val customId = layer.customFontId
                if (!customId.isNullOrBlank()) {
                    CustomFontRepository.loadTypeface(context, customId)?.let { FontFamily(it) }
                        ?: fontToComposeFamily(layer.font)
                } else {
                    fontToComposeFamily(layer.font)
                }
            }

            CollapsibleInspectorCard(
                title = "Typography",
                icon = Icons.Default.Title,
                badgeText = if (effectiveRtl) "RTL" else "LTR",
                initiallyExpanded = true
            ) {
                InspectorFieldLabel("Layer Name")
                DarkTextInput(
                    value = layer.name,
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(name = it) } },
                    singleLine = true,
                    testTagName = "inspector_layer_name"
                )

                InspectorFieldLabel("Text Content")
                DarkTextInput(
                    value = layer.text,
                    onValueChange = { viewModel.updateTextContent(layer.id, it) },
                    singleLine = false,
                    fontFamily = activeComposeFontFamily,
                    testTagName = "inspector_text_input"
                )

                if (wordCount > 1) {
                    ToolPillButton(
                        label = "Split into Words ($wordCount)",
                        icon = Icons.Default.CallSplit,
                        selected = false,
                        accentColor = StudioColors.AccentAmber,
                        onClick = { viewModel.splitSelectedTextIntoWords(context) },
                        modifier = Modifier.fillMaxWidth(),
                        testTagName = "split_into_words_button"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InspectorFieldLabel("Typeface")
                    ToolPillButton(
                        label = "+ Import Font",
                        icon = Icons.Default.Add,
                        selected = false,
                        onClick = {
                            fontImportLauncher.launch(
                                arrayOf(
                                    "font/ttf",
                                    "font/otf",
                                    "application/x-font-ttf",
                                    "application/x-font-opentype",
                                    "application/font-sfnt",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        testTagName = "import_custom_font_button"
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioFont.entries.forEach { font ->
                        val selected = layer.customFontId == null && layer.font == font
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) StudioColors.AccentAmberMuted else StudioColors.BgDeep)
                                .border(
                                    1.dp,
                                    if (selected) StudioColors.AccentAmber else StudioColors.BorderSubtle,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { viewModel.setFont(layer.id, font) }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = font.displayName,
                                fontFamily = fontToComposeFamily(font),
                                fontSize = 12.sp,
                                color = if (selected) StudioColors.AccentAmber else StudioColors.TextPrimary
                            )
                        }
                    }

                    uiState.importedFonts.forEach { imported ->
                        val selected = layer.customFontId == imported.id
                        val customFamily = remember(imported.id) {
                            CustomFontRepository.loadTypeface(context, imported.id)?.let { FontFamily(it) }
                                ?: InterFontFamily
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) StudioColors.AccentAmberMuted else StudioColors.BgDeep)
                                .border(
                                    1.dp,
                                    if (selected) StudioColors.AccentAmber else StudioColors.BorderStrong,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { viewModel.setCustomFont(layer.id, imported) }
                                .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                                .testTag("custom_font_chip_${imported.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = imported.displayName,
                                fontFamily = customFamily,
                                fontSize = 12.sp,
                                color = if (selected) StudioColors.AccentAmber else StudioColors.TextPrimary
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove imported font ${imported.displayName}",
                                tint = StudioColors.TextMuted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { viewModel.deleteImportedFont(context, imported.id) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextDirectionMode.entries.forEach { mode ->
                        ToolPillButton(
                            label = mode.label,
                            selected = layer.textDirection == mode,
                            onClick = { viewModel.setTextDirection(layer.id, mode) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextAlignMode.entries.forEach { align ->
                        ToolPillButton(
                            label = align.label,
                            selected = layer.textAlign == align,
                            onClick = { viewModel.setTextAlign(layer.id, align) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ToolPillButton(
                        label = "Bold",
                        icon = Icons.Default.FormatBold,
                        selected = layer.fontWeightBold,
                        onClick = { viewModel.updateLayer(layer.id) { it.copy(fontWeightBold = !it.fontWeightBold) } }
                    )
                }

                PrecisionPropertySlider(
                    label = "Font Size",
                    value = layer.fontSize,
                    valueRange = 16f..220f,
                    unit = "px",
                    decimals = 0,
                    defaultValue = 72f,
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(fontSize = it) } },
                    onDragStart = { viewModel.beginContinuousEdit() },
                    onDragEnd = { viewModel.endContinuousEdit() }
                )

                val evalTracking = TransformEngine.evaluateProperty(layer, AnimatableProperty.TRACKING, frame)
                val trackKfs = layer.tracks[AnimatableProperty.TRACKING].orEmpty()
                PrecisionPropertySlider(
                    label = "Tracking",
                    value = if (isArabic) 0f else evalTracking,
                    valueRange = -8f..50f,
                    unit = "px",
                    defaultValue = 0f,
                    enabled = !isArabic,
                    disabledBadge = if (isArabic) "Arabic Safe (0px)" else null,
                    isAnimated = trackKfs.isNotEmpty(),
                    hasKeyframeAtCurrentFrame = trackKfs.any { it.frame == uiState.currentFrame },
                    onToggleStopwatch = { viewModel.togglePropertyStopwatch(layer.id, AnimatableProperty.TRACKING) },
                    onToggleKeyframe = { viewModel.toggleKeyframeAtCurrentFrame(layer.id, AnimatableProperty.TRACKING) },
                    onValueChange = { viewModel.setPropertyValueAtCurrentFrame(layer.id, AnimatableProperty.TRACKING, it, recordUndo = false) },
                    onDragStart = { viewModel.beginContinuousEdit() },
                    onDragEnd = { viewModel.endContinuousEdit() }
                )

                InspectorFieldLabel("Text Color")
                ColorSwatchRow(
                    selectedHex = layer.textColorHex,
                    onSelectHex = { hex -> viewModel.updateLayer(layer.id) { it.copy(textColorHex = hex) } }
                )
            }
        }

        LayerType.SHAPE -> {
            CollapsibleInspectorCard(
                title = "Shape Geometry",
                icon = Icons.Default.Category,
                badgeText = layer.shapeKind.label,
                initiallyExpanded = true
            ) {
                InspectorFieldLabel("Layer Name")
                DarkTextInput(
                    value = layer.name,
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(name = it) } },
                    singleLine = true,
                    testTagName = "inspector_layer_name"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    ShapeKind.entries.forEach { kind ->
                        ToolPillButton(
                            label = kind.label,
                            selected = layer.shapeKind == kind,
                            onClick = { viewModel.updateLayer(layer.id) { it.copy(shapeKind = kind) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                PrecisionPropertySlider(
                    label = "Width",
                    value = layer.shapeWidth,
                    valueRange = 8f..1200f,
                    unit = "px",
                    decimals = 0,
                    defaultValue = 200f,
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(shapeWidth = it) } },
                    onDragStart = { viewModel.beginContinuousEdit() },
                    onDragEnd = { viewModel.endContinuousEdit() }
                )
                PrecisionPropertySlider(
                    label = if (layer.shapeKind == ShapeKind.LINE) "Thickness" else "Height",
                    value = layer.shapeHeight,
                    valueRange = 2f..900f,
                    unit = "px",
                    decimals = 0,
                    defaultValue = if (layer.shapeKind == ShapeKind.LINE) 6f else 200f,
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(shapeHeight = it) } },
                    onDragStart = { viewModel.beginContinuousEdit() },
                    onDragEnd = { viewModel.endContinuousEdit() }
                )
                if (layer.shapeKind == ShapeKind.RECTANGLE) {
                    PrecisionPropertySlider(
                        label = "Corner Radius",
                        value = layer.cornerRadius,
                        valueRange = 0f..120f,
                        unit = "px",
                        decimals = 0,
                        defaultValue = 0f,
                        onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(cornerRadius = it) } },
                        onDragStart = { viewModel.beginContinuousEdit() },
                        onDragEnd = { viewModel.endContinuousEdit() }
                    )
                }
            }
            ShapeStrokeAndTrimCard(layer = layer, uiState = uiState, viewModel = viewModel)
        }

        LayerType.NULL -> {
            CollapsibleInspectorCard(
                title = "Null Controller",
                icon = Icons.Default.AccountTree,
                initiallyExpanded = true
            ) {
                InspectorFieldLabel("Layer Name")
                DarkTextInput(
                    value = layer.name,
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(name = it) } },
                    singleLine = true,
                    testTagName = "inspector_layer_name"
                )
                Text(
                    text = "Invisible camera/rig controller. Parent Text or Shape layers to this Null to drive unified pans, zoom, or delayed follow-through motion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextSecondary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransformCards(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val frame = uiState.currentFrame.toFloat()
    val compW = uiState.project.composition.width.toFloat()
    val compH = uiState.project.composition.height.toFloat()
    val layersById = remember(uiState.project.layers) { uiState.project.layers.associateBy { it.id } }
    var parentMenuOpen by remember { mutableStateOf(false) }

    // 1. Core Transform Card (Scrubbable Numeric Pills + 44dp Keyframe Diamonds)
    CollapsibleInspectorCard(
        title = "Transform",
        icon = Icons.Default.OpenWith,
        initiallyExpanded = true
    ) {
        AnimatableSliderRow(layer, AnimatableProperty.POSITION_X, -compW * 0.5f..compW * 1.5f, compW * 0.5f, frame, uiState.currentFrame, viewModel)
        AnimatableSliderRow(layer, AnimatableProperty.POSITION_Y, -compH * 0.5f..compH * 1.5f, compH * 0.5f, frame, uiState.currentFrame, viewModel)
        AnimatableSliderRow(layer, AnimatableProperty.SCALE_X, 0f..350f, 100f, frame, uiState.currentFrame, viewModel)
        AnimatableSliderRow(layer, AnimatableProperty.SCALE_Y, 0f..350f, 100f, frame, uiState.currentFrame, viewModel)
        AnimatableSliderRow(layer, AnimatableProperty.ROTATION, -360f..360f, 0f, frame, uiState.currentFrame, viewModel)
        AnimatableSliderRow(layer, AnimatableProperty.OPACITY, 0f..100f, 100f, frame, uiState.currentFrame, viewModel)

        HorizontalDivider(color = StudioColors.BorderSubtle)
        InspectorFieldLabel("Anchor Point (Zero-Jump)")
        PrecisionPropertySlider(
            label = "Anchor X",
            value = layer.anchorX,
            valueRange = -400f..400f,
            unit = "px",
            defaultValue = 0f,
            onValueChange = { targetAx ->
                viewModel.moveAnchorZeroJump(layer.id, targetAx - layer.anchorX, 0f, recordUndo = false)
            },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
        PrecisionPropertySlider(
            label = "Anchor Y",
            value = layer.anchorY,
            valueRange = -400f..400f,
            unit = "px",
            defaultValue = 0f,
            onValueChange = { targetAy ->
                viewModel.moveAnchorZeroJump(layer.id, 0f, targetAy - layer.anchorY, recordUndo = false)
            },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
    }

    // 2. Spatial Motion Path Card (Collapsed by default unless path exists)
    val waypoints = remember(layer.tracks) { SpatialPathEngine.extractWaypoints(layer) }
    val isCurved = remember(layer.tracks) { SpatialPathEngine.hasCurvedSpatialTangents(layer) }
    CollapsibleInspectorCard(
        title = "Motion Path",
        icon = Icons.Default.Gesture,
        badgeText = if (waypoints.size >= 2) "${waypoints.size} pts" else null,
        isActive = isCurved,
        initiallyExpanded = waypoints.size >= 2
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            ToolPillButton(
                label = "Smooth Curve",
                icon = Icons.Default.Gesture,
                selected = isCurved,
                onClick = { viewModel.smoothSpatialPath(layer.id) },
                modifier = Modifier.weight(1f),
                testTagName = "spatial_smooth_curve_btn"
            )
            ToolPillButton(
                label = "Linear Path",
                icon = Icons.Default.LinearScale,
                selected = !isCurved && waypoints.size >= 2,
                onClick = { viewModel.linearizeSpatialPath(layer.id) },
                modifier = Modifier.weight(1f),
                testTagName = "spatial_linear_path_btn"
            )
        }
        ToolPillButton(
            label = if (uiState.activeTool == StageTool.PATH) "Editing Path on Stage" else "Edit Path Handles on Stage",
            icon = Icons.Default.Gesture,
            selected = uiState.activeTool == StageTool.PATH,
            onClick = { viewModel.togglePathTool() },
            modifier = Modifier.fillMaxWidth()
        )
    }

    // 3. Parenting & Follow Delay Card
    CollapsibleInspectorCard(
        title = "Parenting & Delay",
        icon = Icons.Default.AccountTree,
        badgeText = layer.parentId?.let { layersById[it]?.name?.take(10) },
        isActive = layer.parentId != null,
        initiallyExpanded = layer.parentId != null
    ) {
        Box {
            val parentName = layer.parentId?.let { layersById[it]?.name } ?: "None (World Space)"
            ToolPillButton(
                label = "Parent: $parentName",
                icon = Icons.Default.AccountTree,
                selected = layer.parentId != null,
                onClick = { parentMenuOpen = true },
                modifier = Modifier.fillMaxWidth(),
                testTagName = "inspector_parent_selector"
            )
            DropdownMenu(
                expanded = parentMenuOpen,
                onDismissRequest = { parentMenuOpen = false },
                modifier = Modifier
                    .background(StudioColors.SurfaceElevated)
                    .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(10.dp))
            ) {
                DropdownMenuItem(
                    text = { Text("None (World Space)", color = StudioColors.TextSecondary, fontSize = 12.sp) },
                    onClick = {
                        parentMenuOpen = false
                        viewModel.setLayerParent(layer.id, null)
                    }
                )
                uiState.project.layers
                    .filter { it.id != layer.id && !TransformEngine.wouldCreateCycle(layer.id, it.id, layersById) }
                    .forEach { candidate ->
                        DropdownMenuItem(
                            text = { Text("${candidate.name} (${candidate.type.label})", color = StudioColors.TextPrimary, fontSize = 12.sp) },
                            onClick = {
                                parentMenuOpen = false
                                viewModel.setLayerParent(layer.id, candidate.id)
                            }
                        )
                    }
            }
        }

        PrecisionPropertySlider(
            label = "Follow Delay",
            value = layer.followDelayFrames.toFloat(),
            valueRange = 0f..60f,
            unit = "f",
            decimals = 0,
            defaultValue = 0f,
            enabled = layer.parentId != null,
            disabledBadge = if (layer.parentId == null) "Assign Parent" else null,
            onValueChange = { viewModel.setFollowDelay(layer.id, it.toInt(), recordUndo = false) },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
    }

    // 4. Quick Layout & Alignment Card
    CollapsibleInspectorCard(
        title = "Align & Layout",
        icon = Icons.Default.GridView,
        initiallyExpanded = false
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AlignCanvasTarget.entries.forEach { target ->
                ToolPillButton(
                    label = target.label,
                    selected = false,
                    onClick = { viewModel.alignSelectedToCanvas(context, target) }
                )
            }
        }

        InspectorFieldLabel("Relative to Parent")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ParentEdgeSnap.entries.forEach { edge ->
                ToolPillButton(
                    label = edge.label,
                    selected = false,
                    onClick = { viewModel.snapSelectedEdgeToParent(context, edge) }
                )
            }
            ToolPillButton(
                label = "-90°",
                icon = Icons.Default.Rotate90DegreesCcw,
                selected = false,
                onClick = { viewModel.rotateSelectedRelativeToParent(-90f) }
            )
            ToolPillButton(
                label = "+90°",
                icon = Icons.Default.Rotate90DegreesCw,
                selected = false,
                onClick = { viewModel.rotateSelectedRelativeToParent(90f) }
            )
        }
    }
}

@Composable
private fun AnimatableSliderRow(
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

@Composable
private fun InspectorFieldLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.titleSmall,
        letterSpacing = 0.7.sp,
        color = StudioColors.TextMuted
    )
}

@Composable
private fun DarkTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean,
    fontFamily: FontFamily = InterFontFamily,
    testTagName: String? = null
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = TextStyle(
            fontFamily = fontFamily,
            fontSize = 13.sp,
            color = StudioColors.TextPrimary
        ),
        cursorBrush = SolidColor(StudioColors.AccentAmber),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .clip(RoundedCornerShape(8.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

private fun fontToComposeFamily(font: StudioFont): FontFamily = when (font) {
    StudioFont.CAIRO -> CairoFontFamily
    StudioFont.TAJAWAL -> TajawalFontFamily
    StudioFont.ALEXANDRIA -> AlexandriaFontFamily
    StudioFont.MONTSERRAT -> MontserratFontFamily
    StudioFont.INTER -> InterFontFamily
}
