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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Rotate90DegreesCcw
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.ui.components.ColorSwatchRow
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
import com.example.viewmodel.InspectorTab
import com.example.viewmodel.ParentEdgeSnap
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.random.Random

@Composable
fun InspectorPanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val layer = uiState.selectedLayer

    Column(
        modifier = modifier
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
    ) {
        PanelSectionHeader(
            title = "Inspector",
            trailing = {
                Text(
                    text = layer?.type?.label ?: "None",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.AccentAmber
                )
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.BgDeep)
                .border(1.dp, StudioColors.BorderSubtle)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InspectorTab.entries.forEach { tab ->
                ToolPillButton(
                    label = tab.label,
                    selected = uiState.inspectorTab == tab,
                    onClick = { viewModel.setInspectorTab(tab) },
                    modifier = Modifier.weight(1f),
                    testTagName = "inspector_tab_${tab.name.lowercase()}"
                )
            }
        }

        if (layer == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Select a layer on stage or in the Layers panel to inspect properties.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextMuted
                )
            }
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (uiState.inspectorTab) {
                InspectorTab.CONTENT -> ContentInspectorSection(layer, uiState, viewModel)
                InspectorTab.TRANSFORM -> TransformInspectorSection(layer, uiState, viewModel)
                InspectorTab.EFFECTS -> EffectsInspectorSection(layer, uiState, viewModel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentInspectorSection(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val frame = uiState.currentFrame.toFloat()

    InspectorFieldLabel("Layer Name")
    DarkTextInput(
        value = layer.name,
        onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(name = it) } },
        singleLine = true,
        testTagName = "inspector_layer_name"
    )

    when (layer.type) {
        LayerType.TEXT -> {
            val isArabic = ArabicTextEngine.containsArabic(layer.text)
            val effectiveRtl = ArabicTextEngine.isEffectivelyRtl(layer.text, layer.textDirection)
            val wordCount = remember(layer.text) { Regex("\\S+").findAll(layer.text).count() }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                InspectorFieldLabel("Text Content")
                Text(
                    text = if (effectiveRtl) "RTL CONNECTED" else "LTR",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = if (effectiveRtl) StudioColors.AccentCyan else StudioColors.TextMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (effectiveRtl) StudioColors.AccentCyanMuted else StudioColors.SurfaceControl)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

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

            DarkTextInput(
                value = layer.text,
                onValueChange = { viewModel.updateTextContent(layer.id, it) },
                singleLine = false,
                fontFamily = activeComposeFontFamily,
                testTagName = "inspector_text_input"
            )

            ToolPillButton(
                label = "Split into Words ($wordCount)",
                icon = Icons.Default.CallSplit,
                selected = wordCount > 1,
                accentColor = StudioColors.AccentCyan,
                onClick = { viewModel.splitSelectedTextIntoWords(context) },
                modifier = Modifier.fillMaxWidth(),
                testTagName = "split_into_words_button"
            )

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
                    accentColor = StudioColors.AccentCyan,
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
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                StudioFont.entries.forEach { font ->
                    val selected = layer.customFontId == null && layer.font == font
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) StudioColors.AccentAmberMuted else StudioColors.SurfaceControl)
                            .border(
                                1.dp,
                                if (selected) StudioColors.AccentAmber else StudioColors.BorderSubtle,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { viewModel.setFont(layer.id, font) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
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
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) StudioColors.AccentAmberMuted else StudioColors.SurfaceControl)
                            .border(
                                1.dp,
                                if (selected) StudioColors.AccentAmber else StudioColors.AccentCyan.copy(alpha = 0.45f),
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { viewModel.setCustomFont(layer.id, imported) }
                            .padding(start = 8.dp, end = 5.dp, top = 5.dp, bottom = 5.dp)
                            .testTag("custom_font_chip_${imported.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                .size(13.dp)
                                .clickable { viewModel.deleteImportedFont(context, imported.id) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    InspectorFieldLabel("Direction")
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        TextDirectionMode.entries.forEach { mode ->
                            ToolPillButton(
                                label = mode.label,
                                selected = layer.textDirection == mode,
                                accentColor = StudioColors.AccentCyan,
                                onClick = { viewModel.setTextDirection(layer.id, mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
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

        LayerType.SHAPE -> {
            InspectorFieldLabel("Shape Kind")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    onValueChange = { viewModel.updateLayer(layer.id, recordUndo = false) { l -> l.copy(cornerRadius = it) } },
                    onDragStart = { viewModel.beginContinuousEdit() },
                    onDragEnd = { viewModel.endContinuousEdit() }
                )
            }
            ShapeStrokeAndTrimCard(
                layer = layer,
                uiState = uiState,
                viewModel = viewModel
            )
        }

        LayerType.NULL -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.AccentCyanMuted)
                    .border(1.dp, StudioColors.AccentCyan.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = "Null / Camera Controller Layer. Invisible in final render. Parent Text or Shape layers to this controller to drive unified camera zoom, pans, or delayed follow-through motion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransformInspectorSection(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val frame = uiState.currentFrame.toFloat()
    val layersById = remember(uiState.project.layers) { uiState.project.layers.associateBy { it.id } }
    var parentMenuOpen by remember { mutableStateOf(false) }

    // Spatial Motion Path Card
    val waypoints = remember(layer.tracks) { SpatialPathEngine.extractWaypoints(layer) }
    val isCurved = remember(layer.tracks) { SpatialPathEngine.hasCurvedSpatialTangents(layer) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (isCurved) StudioColors.AccentCyan.copy(alpha = 0.55f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            InspectorFieldLabel("Spatial Motion Path")
            Text(
                text = if (waypoints.size >= 2) "${waypoints.size} PTS" else "ADD 2+ POS KF",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = if (waypoints.size >= 2) StudioColors.AccentAmber else StudioColors.TextMuted
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ToolPillButton(
                label = "Smooth Curve",
                icon = Icons.Default.Gesture,
                selected = isCurved,
                accentColor = StudioColors.AccentCyan,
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
        Text(
            text = "Drag cyan Bezier handles on canvas to curve path; speed dots reflect Bezier Graph timing.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.TextMuted
        )
    }

    // Parenting & Follow Delay Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        InspectorFieldLabel("Parenting & Follow Delay")
        Box {
            val parentName = layer.parentId?.let { layersById[it]?.name } ?: "None (World Space)"
            ToolPillButton(
                label = "Parent: $parentName",
                icon = Icons.Default.AccountTree,
                selected = layer.parentId != null,
                accentColor = StudioColors.AccentCyan,
                onClick = { parentMenuOpen = true },
                modifier = Modifier.fillMaxWidth(),
                testTagName = "inspector_parent_selector"
            )
            DropdownMenu(
                expanded = parentMenuOpen,
                onDismissRequest = { parentMenuOpen = false },
                modifier = Modifier.background(StudioColors.SurfaceElevated)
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
            enabled = layer.parentId != null,
            disabledBadge = if (layer.parentId == null) "Assign Parent" else null,
            onValueChange = { viewModel.setFollowDelay(layer.id, it.toInt(), recordUndo = false) },
            onDragStart = { viewModel.beginContinuousEdit() },
            onDragEnd = { viewModel.endContinuousEdit() }
        )
    }

    // Quick Layout Helpers
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        InspectorFieldLabel("Quick Layout Helpers")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ParentEdgeSnap.entries.forEach { edge ->
                ToolPillButton(
                    label = edge.label,
                    selected = false,
                    accentColor = StudioColors.AccentCyan,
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

    val compW = uiState.project.composition.width.toFloat()
    val compH = uiState.project.composition.height.toFloat()

    AnimatableSliderRow(layer, AnimatableProperty.POSITION_X, -compW * 0.5f..compW * 1.5f, frame, uiState.currentFrame, viewModel)
    AnimatableSliderRow(layer, AnimatableProperty.POSITION_Y, -compH * 0.5f..compH * 1.5f, frame, uiState.currentFrame, viewModel)
    AnimatableSliderRow(layer, AnimatableProperty.SCALE_X, 0f..350f, frame, uiState.currentFrame, viewModel)
    AnimatableSliderRow(layer, AnimatableProperty.SCALE_Y, 0f..350f, frame, uiState.currentFrame, viewModel)
    AnimatableSliderRow(layer, AnimatableProperty.ROTATION, -360f..360f, frame, uiState.currentFrame, viewModel)
    AnimatableSliderRow(layer, AnimatableProperty.OPACITY, 0f..100f, frame, uiState.currentFrame, viewModel)

    InspectorFieldLabel("Anchor Point / Pivot (Zero-Jump)")
    PrecisionPropertySlider(
        label = "Anchor X",
        value = layer.anchorX,
        valueRange = -400f..400f,
        unit = "px",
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
        onValueChange = { targetAy ->
            viewModel.moveAnchorZeroJump(layer.id, 0f, targetAy - layer.anchorY, recordUndo = false)
        },
        onDragStart = { viewModel.beginContinuousEdit() },
        onDragEnd = { viewModel.endContinuousEdit() }
    )
}

@Composable
private fun EffectsInspectorSection(
    layer: MotionLayer,
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val frame = uiState.currentFrame.toFloat()

    if (layer.type == LayerType.NULL) {
        ShakeEffectInspectorCard(layer = layer, uiState = uiState, viewModel = viewModel)
        Text(
            text = "Blend Modes, Glow, Echo, Clip Masks, Slice & Shatter apply to Text and Shape layers.",
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.TextMuted
        )
        return
    }

    // Cinematic Pro FX: Blend Mode, Glow, Echo, Deterministic Impact Shake
    BlendModeInspectorCard(layer = layer, viewModel = viewModel)
    GlowEffectInspectorCard(layer = layer, uiState = uiState, viewModel = viewModel)
    EchoEffectInspectorCard(layer = layer, viewModel = viewModel)
    ShakeEffectInspectorCard(layer = layer, uiState = uiState, viewModel = viewModel)

    // 0. Interactive Clip & Reveal Masks (Built-in Mask Box + Shape Track Mattes)
    val maskCfg = layer.mask
    val shapeCandidates = remember(uiState.project.layers, layer.id) {
        uiState.project.layers.filter { it.id != layer.id && it.type == LayerType.SHAPE }
    }
    var matteMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (maskCfg.mode != MaskMode.NONE) StudioColors.AccentCyan.copy(alpha = 0.7f) else StudioColors.BorderSubtle,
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
                Icon(Icons.Default.CropFree, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Clip Mask / Track Matte", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
        }

        // Mask Mode Selector Row (2x2 for crisp legibility in narrow Inspector)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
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
                accentColor = StudioColors.AccentCyan,
                onClick = { viewModel.setMaskMode(context, layer.id, MaskMode.BOX_WIPE) },
                modifier = Modifier.weight(1f),
                testTagName = "mask_mode_box"
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            ToolPillButton(
                label = MaskMode.ALPHA_MATTE.label,
                selected = maskCfg.mode == MaskMode.ALPHA_MATTE,
                accentColor = StudioColors.AccentCyan,
                onClick = { viewModel.setMaskMode(context, layer.id, MaskMode.ALPHA_MATTE) },
                modifier = Modifier.weight(1f),
                testTagName = "mask_mode_alpha"
            )
            ToolPillButton(
                label = MaskMode.ALPHA_INVERTED_MATTE.label,
                selected = maskCfg.mode == MaskMode.ALPHA_INVERTED_MATTE,
                accentColor = StudioColors.AccentCyan,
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
                        label = if (uiState.activeTool == StageTool.MASK) "Editing Mask (K)" else "Edit on Stage (K)",
                        icon = Icons.Default.CropFree,
                        selected = uiState.activeTool == StageTool.MASK,
                        accentColor = StudioColors.AccentCyan,
                        onClick = { viewModel.toggleMaskEditTool() },
                        testTagName = "edit_mask_stage_button"
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Invert", style = MaterialTheme.typography.bodySmall, color = StudioColors.TextSecondary)
                        Spacer(Modifier.width(4.dp))
                        Switch(
                            checked = maskCfg.invert,
                            onCheckedChange = { inv ->
                                viewModel.updateMaskConfig(layer.id) { it.copy(invert = inv) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = StudioColors.BgDeep,
                                checkedTrackColor = StudioColors.AccentCyan
                            ),
                            modifier = Modifier.testTag("switch_mask_invert")
                        )
                    }
                }

                val compW = uiState.project.composition.width.toFloat()
                val compH = uiState.project.composition.height.toFloat()
                AnimatableSliderRow(layer, AnimatableProperty.MASK_X, -compW * 0.5f..compW * 1.5f, frame, uiState.currentFrame, viewModel)
                AnimatableSliderRow(layer, AnimatableProperty.MASK_Y, -compH * 0.5f..compH * 1.5f, frame, uiState.currentFrame, viewModel)
                AnimatableSliderRow(layer, AnimatableProperty.MASK_WIDTH, 16f..1600f, frame, uiState.currentFrame, viewModel)
                AnimatableSliderRow(layer, AnimatableProperty.MASK_HEIGHT, 16f..1200f, frame, uiState.currentFrame, viewModel)
                AnimatableSliderRow(layer, AnimatableProperty.MASK_ROTATION, -180f..180f, frame, uiState.currentFrame, viewModel)
                AnimatableSliderRow(layer, AnimatableProperty.MASK_FEATHER, 0f..80f, frame, uiState.currentFrame, viewModel)
            }

            MaskMode.ALPHA_MATTE, MaskMode.ALPHA_INVERTED_MATTE -> {
                val activeSourceName = shapeCandidates.firstOrNull { it.id == maskCfg.trackMatteLayerId }?.name
                    ?: "Select Shape Layer"
                Box {
                    ToolPillButton(
                        label = "Matte: $activeSourceName",
                        icon = Icons.Default.Layers,
                        selected = maskCfg.trackMatteLayerId != null,
                        accentColor = StudioColors.AccentCyan,
                        onClick = { matteMenuOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                        testTagName = "track_matte_source_selector"
                    )
                    DropdownMenu(
                        expanded = matteMenuOpen,
                        onDismissRequest = { matteMenuOpen = false },
                        modifier = Modifier.background(StudioColors.SurfaceElevated)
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
                                            color = if (shape.id == maskCfg.trackMatteLayerId) StudioColors.AccentCyan else StudioColors.TextPrimary,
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
                    text = "Source Shape layer is auto-hidden from direct render; its animated silhouette drives ${maskCfg.mode.label}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextMuted
                )
            }

            MaskMode.NONE -> Unit
        }
    }

    // 1. Offscreen Slice / Cut Effect
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (layer.sliceEffect.enabled) StudioColors.AccentCyan.copy(alpha = 0.6f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ContentCut, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Slice / Cut (Offscreen)", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
            Switch(
                checked = layer.sliceEffect.enabled,
                onCheckedChange = { enabled ->
                    viewModel.updateSliceEffect(layer.id) { it.copy(enabled = enabled) }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentCyan
                ),
                modifier = Modifier.testTag("switch_slice_effect")
            )
        }

        if (layer.sliceEffect.enabled) {
            PrecisionPropertySlider(
                label = "Cut Angle",
                value = layer.sliceEffect.cutAngleDeg,
                valueRange = 0f..360f,
                unit = "°",
                decimals = 0,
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
                onValueChange = { viewModel.updateSliceEffect(layer.id, recordUndo = false) { c -> c.copy(cutOffset = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
            AnimatableSliderRow(layer, AnimatableProperty.SLICE_SPLIT_DISTANCE, 0f..220f, frame, uiState.currentFrame, viewModel)
            AnimatableSliderRow(layer, AnimatableProperty.SLICE_SLIDE_OFFSET, -240f..240f, frame, uiState.currentFrame, viewModel)
        }
    }

    // 2. Manual Deterministic Voronoi Shatter Effect
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(
                1.dp,
                if (layer.shatterEffect.enabled) StudioColors.AccentAmber.copy(alpha = 0.7f) else StudioColors.BorderSubtle,
                RoundedCornerShape(4.dp)
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesomeMosaic, contentDescription = null, tint = StudioColors.AccentAmber, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Voronoi Shatter", style = MaterialTheme.typography.titleMedium, color = StudioColors.TextPrimary)
            }
            Switch(
                checked = layer.shatterEffect.enabled,
                onCheckedChange = { enabled ->
                    viewModel.updateShatterEffect(layer.id) { it.copy(enabled = enabled) }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentAmber
                ),
                modifier = Modifier.testTag("switch_shatter_effect")
            )
        }

        if (layer.shatterEffect.enabled) {
            AnimatableSliderRow(layer, AnimatableProperty.SHATTER_PROGRESS, 0f..100f, frame, uiState.currentFrame, viewModel)

            PrecisionPropertySlider(
                label = "Shard Count",
                value = layer.shatterEffect.shardCount.toFloat(),
                valueRange = 4f..36f,
                unit = "",
                decimals = 0,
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
                onValueChange = { viewModel.updateShatterEffect(layer.id, recordUndo = false) { c -> c.copy(rotationSpread = it) } },
                onDragStart = { viewModel.beginContinuousEdit() },
                onDragEnd = { viewModel.endContinuousEdit() }
            )
        }
    }
}

@Composable
private fun AnimatableSliderRow(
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

@Composable
private fun InspectorFieldLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.titleSmall,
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
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp)
    )
}

private fun fontToComposeFamily(font: StudioFont): FontFamily = when (font) {
    StudioFont.CAIRO -> CairoFontFamily
    StudioFont.TAJAWAL -> TajawalFontFamily
    StudioFont.ALEXANDRIA -> AlexandriaFontFamily
    StudioFont.MONTSERRAT -> MontserratFontFamily
    StudioFont.INTER -> InterFontFamily
}
