package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TransformEngine
import com.example.model.LayerType
import com.example.model.MotionLayer
import com.example.model.ShapeKind
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.PanelSectionHeader
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

@Composable
fun LayersPanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val layers = uiState.project.layers
    val layersById = remember(layers) { layers.associateBy { it.id } }
    val displayLayers = remember(layers) { layers.asReversed() }
    val matteSourceIds = uiState.activeTrackMatteSourceIds
    var showShapeMenu by remember { mutableStateOf(false) }

    val selectedLayer = uiState.selectedLayer
    val canSplitSelectedWords = remember(selectedLayer?.id, selectedLayer?.text, selectedLayer?.type) {
        selectedLayer != null &&
            selectedLayer.type == LayerType.TEXT &&
            Regex("\\S+").findAll(selectedLayer.text).count() > 1
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .testTag("layers_panel")
    ) {
        PanelSectionHeader(
            title = "Layers",
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${layers.size}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioColors.TextMuted
                    )
                    if (onClose != null) {
                        CompactIconToggle(
                            icon = Icons.Default.Close,
                            contentDescription = "Close Layers panel",
                            selected = false,
                            onClick = onClose,
                            modifier = Modifier.size(32.dp),
                            testTagName = "close_layers_panel"
                        )
                    }
                }
            }
        )

        HorizontalDivider(color = StudioColors.BorderSubtle)

        // Add Layer Action Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ToolPillButton(
                label = "Text",
                icon = Icons.Default.Title,
                selected = false,
                onClick = { viewModel.addLayer(LayerType.TEXT) },
                modifier = Modifier.weight(1f),
                testTagName = "add_text_layer"
            )
            Box(modifier = Modifier.weight(1f)) {
                ToolPillButton(
                    label = "Shape",
                    icon = Icons.Default.Category,
                    selected = showShapeMenu,
                    onClick = { showShapeMenu = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "add_shape_layer"
                )
                DropdownMenu(
                    expanded = showShapeMenu,
                    onDismissRequest = { showShapeMenu = false },
                    modifier = Modifier
                        .background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(10.dp))
                ) {
                    ShapeKind.entries.forEach { kind ->
                        DropdownMenuItem(
                            text = { Text("Add ${kind.label}", style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextPrimary) },
                            onClick = {
                                showShapeMenu = false
                                viewModel.addLayer(LayerType.SHAPE, kind)
                            }
                        )
                    }
                }
            }
            ToolPillButton(
                label = "Null",
                icon = Icons.Default.Add,
                selected = false,
                accentColor = StudioColors.LayerNullDot,
                onClick = { viewModel.addLayer(LayerType.NULL) },
                modifier = Modifier.weight(0.95f),
                testTagName = "add_null_layer"
            )
        }

        // Quick Split Words helper when a multi-word Text layer is selected
        if (canSplitSelectedWords) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            ) {
                ToolPillButton(
                    label = "Split '${selectedLayer?.name?.take(14)}' into Words",
                    icon = Icons.Default.CallSplit,
                    selected = true,
                    accentColor = StudioColors.AccentAmber,
                    onClick = { viewModel.splitSelectedTextIntoWords(context) },
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "layers_split_words_btn"
                )
            }
        }

        HorizontalDivider(color = StudioColors.BorderSubtle)

        // Spacious Layer Stack List
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(displayLayers, key = { _, layer -> layer.id }) { visualIndex, layer ->
                val isSelected = layer.id == uiState.selectedLayerId
                val isSolo = layer.id == uiState.soloLayerId
                val isMatteSource = layer.id in matteSourceIds
                val parentName = layer.parentId?.let { layersById[it]?.name }

                LayerCardItem(
                    layer = layer,
                    allLayers = layers,
                    layersById = layersById,
                    isSelected = isSelected,
                    isSolo = isSolo,
                    isMatteSource = isMatteSource,
                    parentName = parentName,
                    canMoveUp = visualIndex > 0,
                    canMoveDown = visualIndex < displayLayers.lastIndex,
                    onSelect = { viewModel.selectLayer(layer.id) },
                    onToggleVisible = {
                        viewModel.updateLayer(layer.id) { it.copy(visible = !it.visible) }
                    },
                    onToggleSolo = { viewModel.toggleLayerSolo(layer.id) },
                    onToggleLocked = {
                        viewModel.updateLayer(layer.id) { it.copy(locked = !it.locked) }
                    },
                    onAssignParent = { parentId -> viewModel.setLayerParent(layer.id, parentId) },
                    onMoveUp = { viewModel.moveLayerOrder(layer.id, moveUpVisual = true) },
                    onMoveDown = { viewModel.moveLayerOrder(layer.id, moveUpVisual = false) },
                    onDuplicate = { viewModel.duplicateLayer(layer.id) },
                    onDelete = { viewModel.deleteLayer(layer.id) }
                )
            }
        }
    }
}

@Composable
private fun LayerCardItem(
    layer: MotionLayer,
    allLayers: List<MotionLayer>,
    layersById: Map<String, MotionLayer>,
    isSelected: Boolean,
    isSolo: Boolean,
    isMatteSource: Boolean,
    parentName: String?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSelect: () -> Unit,
    onToggleVisible: () -> Unit,
    onToggleSolo: () -> Unit,
    onToggleLocked: () -> Unit,
    onAssignParent: (String?) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var parentMenuOpen by remember { mutableStateOf(false) }

    val typeDotColor = when (layer.type) {
        LayerType.TEXT -> StudioColors.LayerTextDot
        LayerType.SHAPE -> StudioColors.LayerShapeDot
        LayerType.NULL -> StudioColors.LayerNullDot
    }

    val cardBg = if (isSelected) StudioColors.SurfaceElevated else StudioColors.SurfaceControl.copy(alpha = 0.55f)
    val cardBorder = if (isSelected) StudioColors.AccentAmber.copy(alpha = 0.75f) else StudioColors.BorderSubtle

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("layer_card_${layer.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top row: Layer type dot + Name + Visibility / Solo / Lock toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(typeDotColor)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (layer.visible) StudioColors.TextPrimary else StudioColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = buildList {
                        add(layer.type.label)
                        if (isMatteSource) add("Matte Source")
                        if (layer.mask.mode != com.example.model.MaskMode.NONE) add(layer.mask.mode.label)
                    }.joinToString(" · ")
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMatteSource) StudioColors.AccentCyan else StudioColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Visibility, Solo (S), and Lock buttons with comfortable touch size
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SmallLayerToggleButton(
                    active = layer.visible,
                    activeColor = StudioColors.TextPrimary,
                    onClick = onToggleVisible,
                    testTagName = "layer_vis_${layer.id}"
                ) {
                    Icon(
                        imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = if (layer.visible) "Hide ${layer.name}" else "Show ${layer.name}",
                        tint = if (layer.visible) StudioColors.TextPrimary else StudioColors.TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }

                SmallLayerToggleButton(
                    active = isSolo,
                    activeColor = StudioColors.AccentAmber,
                    onClick = onToggleSolo,
                    testTagName = "layer_solo_${layer.id}"
                ) {
                    Text(
                        text = "S",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (isSolo) StudioColors.AccentAmber else StudioColors.TextMuted
                    )
                }

                SmallLayerToggleButton(
                    active = layer.locked,
                    activeColor = StudioColors.AccentAmber,
                    onClick = onToggleLocked,
                    testTagName = "layer_lock_${layer.id}"
                ) {
                    Icon(
                        imageVector = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (layer.locked) "Unlock ${layer.name}" else "Lock ${layer.name}",
                        tint = if (layer.locked) StudioColors.AccentAmber else StudioColors.TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Bottom row: Parenting selector + Layer Order / Duplicate / Delete (shown cleanly when selected or parented)
        if (isSelected || parentName != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (parentName != null) StudioColors.AccentAmberMuted else StudioColors.BgDeep)
                            .border(
                                1.dp,
                                if (parentName != null) StudioColors.AccentAmber.copy(alpha = 0.6f) else StudioColors.BorderSubtle,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable(role = Role.Button) { parentMenuOpen = true }
                            .heightIn(min = 32.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountTree,
                            contentDescription = "Assign parent layer",
                            tint = if (parentName != null) StudioColors.AccentAmber else StudioColors.TextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = parentName?.let { "Parent: $it" } ?: "Parent: None",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (parentName != null) StudioColors.AccentAmber else StudioColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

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
                                onAssignParent(null)
                            }
                        )
                        allLayers
                            .filter { it.id != layer.id && !TransformEngine.wouldCreateCycle(layer.id, it.id, layersById) }
                            .forEach { candidate ->
                                DropdownMenuItem(
                                    text = { Text("${candidate.name} (${candidate.type.label})", color = StudioColors.TextPrimary, fontSize = 12.sp) },
                                    onClick = {
                                        parentMenuOpen = false
                                        onAssignParent(candidate.id)
                                    }
                                )
                            }
                    }
                }

                if (isSelected) {
                    Spacer(Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SmallLayerActionIcon(
                            icon = Icons.Default.ArrowUpward,
                            contentDescription = "Move layer up",
                            enabled = canMoveUp,
                            onClick = onMoveUp
                        )
                        SmallLayerActionIcon(
                            icon = Icons.Default.ArrowDownward,
                            contentDescription = "Move layer down",
                            enabled = canMoveDown,
                            onClick = onMoveDown
                        )
                        SmallLayerActionIcon(
                            icon = Icons.Default.ContentCopy,
                            contentDescription = "Duplicate layer",
                            enabled = true,
                            onClick = onDuplicate
                        )
                        SmallLayerActionIcon(
                            icon = Icons.Default.DeleteOutline,
                            contentDescription = "Delete layer",
                            enabled = true,
                            tint = StudioColors.DangerRed,
                            onClick = onDelete
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallLayerToggleButton(
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTagName: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.14f) else StudioColors.BgDeep)
            .border(
                1.dp,
                if (active) activeColor.copy(alpha = 0.55f) else StudioColors.BorderSubtle,
                RoundedCornerShape(8.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun SmallLayerActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tint: Color = StudioColors.TextSecondary,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else StudioColors.TextMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(14.dp)
        )
    }
}
