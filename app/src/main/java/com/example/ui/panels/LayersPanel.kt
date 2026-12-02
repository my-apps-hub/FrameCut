package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TransformEngine
import com.example.model.LayerType
import com.example.model.MotionLayer
import com.example.model.ShapeKind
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
    modifier: Modifier = Modifier
) {
    val layersTopToBottom = remember(uiState.project.layers) { uiState.project.layers.asReversed() }
    val layersById = remember(uiState.project.layers) { uiState.project.layers.associateBy { it.id } }
    var showShapeMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
    ) {
        PanelSectionHeader(
            title = "Layers & Parenting",
            trailing = {
                Text(
                    text = "${uiState.project.layers.size}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.TextMuted
                )
            }
        )

        // Add Layer Action Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.BgDeep)
                .border(1.dp, StudioColors.BorderSubtle)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ToolPillButton(
                label = "+ Text",
                icon = Icons.Default.Title,
                selected = false,
                onClick = { viewModel.addLayer(LayerType.TEXT) },
                modifier = Modifier.weight(1f),
                testTagName = "add_text_layer_button"
            )
            Box(modifier = Modifier.weight(1f)) {
                ToolPillButton(
                    label = "+ Shape",
                    icon = Icons.Default.Category,
                    selected = showShapeMenu,
                    onClick = { showShapeMenu = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "add_shape_layer_button"
                )
                DropdownMenu(
                    expanded = showShapeMenu,
                    onDismissRequest = { showShapeMenu = false },
                    modifier = Modifier.background(StudioColors.SurfaceElevated)
                ) {
                    ShapeKind.entries.forEach { kind ->
                        DropdownMenuItem(
                            text = { Text(kind.label, color = StudioColors.TextPrimary, fontSize = 12.sp) },
                            onClick = {
                                showShapeMenu = false
                                viewModel.addLayer(LayerType.SHAPE, kind)
                            }
                        )
                    }
                }
            }
            ToolPillButton(
                label = "+ Null",
                icon = Icons.Default.MyLocation,
                selected = false,
                accentColor = StudioColors.AccentCyan,
                onClick = { viewModel.addLayer(LayerType.NULL) },
                modifier = Modifier.weight(1f),
                testTagName = "add_null_layer_button"
            )
        }

        // Layer Stack List
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(layersTopToBottom, key = { it.id }) { layer ->
                val isSelected = layer.id == uiState.selectedLayerId
                val isMatteSource = layer.id in uiState.activeTrackMatteSourceIds
                LayerRowCard(
                    layer = layer,
                    allLayers = uiState.project.layers,
                    layersById = layersById,
                    isSelected = isSelected,
                    isMatteSource = isMatteSource,
                    onSelect = { viewModel.selectLayer(layer.id) },
                    onToggleVisible = { viewModel.updateLayer(layer.id) { it.copy(visible = !it.visible) } },
                    onToggleLock = { viewModel.updateLayer(layer.id) { it.copy(locked = !it.locked) } },
                    onMoveUp = { viewModel.moveLayerOrder(layer.id, moveUpVisual = true) },
                    onMoveDown = { viewModel.moveLayerOrder(layer.id, moveUpVisual = false) },
                    onDuplicate = { viewModel.duplicateLayer(layer.id) },
                    onDelete = { viewModel.deleteLayer(layer.id) },
                    onSelectParent = { parentId -> viewModel.setLayerParent(layer.id, parentId) }
                )
            }
        }
    }
}

@Composable
private fun LayerRowCard(
    layer: MotionLayer,
    allLayers: List<MotionLayer>,
    layersById: Map<String, MotionLayer>,
    isSelected: Boolean,
    isMatteSource: Boolean,
    onSelect: () -> Unit,
    onToggleVisible: () -> Unit,
    onToggleLock: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onSelectParent: (String?) -> Unit
) {
    var parentMenuOpen by remember { mutableStateOf(false) }
    val bg = if (isSelected) StudioColors.SurfaceControl else StudioColors.SurfaceElevated
    val border = if (isSelected) StudioColors.AccentAmber else StudioColors.BorderSubtle
    val typeColor = when (layer.type) {
        LayerType.TEXT -> StudioColors.AccentAmber
        LayerType.SHAPE -> StudioColors.TextPrimary
        LayerType.NULL -> StudioColors.AccentCyan
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("layer_card_${layer.id}")
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (layer.type) {
                    LayerType.TEXT -> Icons.Default.Title
                    LayerType.SHAPE -> Icons.Default.Category
                    LayerType.NULL -> Icons.Default.MyLocation
                },
                contentDescription = layer.type.label,
                tint = typeColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = layer.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (layer.visible && !isMatteSource) StudioColors.TextPrimary else StudioColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (isMatteSource) {
                Text(
                    text = "MATTE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = StudioColors.AccentCyan,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(StudioColors.AccentCyanMuted)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            } else if (layer.mask.mode != com.example.model.MaskMode.NONE) {
                Text(
                    text = "MSK",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = StudioColors.AccentCyan,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(StudioColors.AccentCyanMuted)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            // Keyframe count badge
            val kfCount = layer.tracks.values.sumOf { it.size }
            if (kfCount > 0) {
                Text(
                    text = "◆$kfCount",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.AccentAmber,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            Icon(
                imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = "Toggle visibility",
                tint = if (layer.visible) StudioColors.TextSecondary else StudioColors.TextMuted,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onToggleVisible)
                    .padding(3.dp)
            )
            Icon(
                imageVector = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = "Toggle lock",
                tint = if (layer.locked) StudioColors.AccentAmber else StudioColors.TextMuted,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onToggleLock)
                    .padding(3.dp)
            )
        }

        Spacer(Modifier.height(4.dp))

        // Parenting + Layer Utility Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                val parentName = layer.parentId?.let { layersById[it]?.name } ?: "No Parent"
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (layer.parentId != null) StudioColors.AccentCyanMuted else StudioColors.BgDeep)
                        .border(
                            1.dp,
                            if (layer.parentId != null) StudioColors.AccentCyan.copy(alpha = 0.6f) else StudioColors.BorderSubtle,
                            RoundedCornerShape(3.dp)
                        )
                        .clickable { parentMenuOpen = true }
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (layer.parentId != null) Icons.Default.Link else Icons.Default.AccountTree,
                        contentDescription = "Select parent layer",
                        tint = if (layer.parentId != null) StudioColors.AccentCyan else StudioColors.TextMuted,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (layer.parentId != null && layer.followDelayFrames > 0) {
                            "$parentName (+${layer.followDelayFrames}f)"
                        } else parentName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (layer.parentId != null) StudioColors.AccentCyan else StudioColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DropdownMenu(
                    expanded = parentMenuOpen,
                    onDismissRequest = { parentMenuOpen = false },
                    modifier = Modifier.background(StudioColors.SurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("None (World Space)", color = StudioColors.TextSecondary, fontSize = 12.sp) },
                        onClick = {
                            parentMenuOpen = false
                            onSelectParent(null)
                        }
                    )
                    allLayers
                        .filter { it.id != layer.id && !TransformEngine.wouldCreateCycle(layer.id, it.id, layersById) }
                        .forEach { candidate ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${candidate.name} (${candidate.type.label})",
                                        color = if (candidate.id == layer.parentId) StudioColors.AccentCyan else StudioColors.TextPrimary,
                                        fontSize = 12.sp
                                    )
                                },
                                onClick = {
                                    parentMenuOpen = false
                                    onSelectParent(candidate.id)
                                }
                            )
                        }
                }
            }

            if (isSelected) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallLayerIconBtn(Icons.Default.ArrowUpward, "Move layer up", onMoveUp)
                    SmallLayerIconBtn(Icons.Default.ArrowDownward, "Move layer down", onMoveDown)
                    SmallLayerIconBtn(Icons.Default.ContentCopy, "Duplicate layer", onDuplicate)
                    SmallLayerIconBtn(Icons.Default.DeleteOutline, "Delete layer", onDelete, tint = StudioColors.PlayheadRed)
                }
            }
        }
    }
}

@Composable
private fun SmallLayerIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cd: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = StudioColors.TextSecondary
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(StudioColors.BgDeep)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = cd, tint = tint, modifier = Modifier.size(13.dp))
    }
}
