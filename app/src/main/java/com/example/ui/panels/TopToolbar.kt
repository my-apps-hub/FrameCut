package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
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
import com.example.model.AspectRatioPreset
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.SegmentedPillBar
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

private val STAGE_MODE_PILL_TOOLS = listOf(
    StageTool.SELECT,
    StageTool.PIVOT,
    StageTool.MASK,
    StageTool.PATH
)

@Composable
fun TopToolbar(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var settingsMenuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .padding(horizontal = 12.dp)
    ) {
        val isCompactWidth = maxWidth < 680.dp
        val showProjectTitle = maxWidth >= 560.dp
        val showModeIcons = maxWidth >= 820.dp

        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // LEFT GROUP: Projects button + subtle FrameCut brand + Active Project Name
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                CompactIconToggle(
                    icon = Icons.Default.FolderOpen,
                    contentDescription = "Open Projects Library",
                    selected = uiState.showProjectsDialog,
                    accentColor = StudioColors.AccentAmber,
                    onClick = { viewModel.setProjectsDialogVisible(true, context) },
                    testTagName = "action_projects_drawer"
                )

                if (showProjectTitle) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.widthIn(max = if (isCompactWidth) 140.dp else 230.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(StudioColors.AccentAmber)
                        )
                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = "FRAMECUT",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 1.2.sp,
                                color = StudioColors.TextMuted,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = uiState.project.name.ifBlank { "Untitled Composition" },
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 12.sp,
                                color = StudioColors.TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            // CENTER GROUP: Clean Segmented Stage Mode Pill (Transform | Pivot | Mask | Path)
            Box(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                SegmentedPillBar(
                    items = STAGE_MODE_PILL_TOOLS,
                    selectedItem = if (uiState.activeTool in STAGE_MODE_PILL_TOOLS) uiState.activeTool else StageTool.SELECT,
                    labelProvider = { it.label },
                    iconProvider = if (showModeIcons) {
                        { tool ->
                            when (tool) {
                                StageTool.SELECT -> Icons.Default.NearMe
                                StageTool.PIVOT -> Icons.Default.CenterFocusStrong
                                StageTool.MASK -> Icons.Default.CropFree
                                StageTool.PATH -> Icons.Default.Gesture
                                StageTool.PAN -> Icons.Default.NearMe
                            }
                        }
                    } else null,
                    onSelect = { tool -> viewModel.setTool(tool) },
                    testTagPrefix = "stage_mode"
                )
            }

            Spacer(Modifier.width(10.dp))

            // RIGHT GROUP: Undo / Redo + Settings Popover + Primary Export Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactIconToggle(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    selected = false,
                    accentColor = StudioColors.TextPrimary,
                    onClick = { viewModel.undo() },
                    modifier = Modifier.background(Color.Transparent),
                    testTagName = "action_undo"
                )
                CompactIconToggle(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    selected = false,
                    accentColor = StudioColors.TextPrimary,
                    onClick = { viewModel.redo() },
                    testTagName = "action_redo"
                )

                // Compact Settings Popover
                Box {
                    CompactIconToggle(
                        icon = Icons.Default.Settings,
                        contentDescription = "Composition and Canvas Settings",
                        selected = settingsMenuOpen,
                        accentColor = StudioColors.AccentAmber,
                        onClick = { settingsMenuOpen = true },
                        testTagName = "action_settings_popover"
                    )

                    DropdownMenu(
                        expanded = settingsMenuOpen,
                        onDismissRequest = { settingsMenuOpen = false },
                        modifier = Modifier
                            .width(268.dp)
                            .background(StudioColors.SurfaceElevated)
                            .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(10.dp))
                    ) {
                        // Aspect Ratio selector
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ASPECT RATIO",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = StudioColors.TextMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AspectRatioPreset.entries.forEach { preset ->
                                    ToolPillButton(
                                        label = preset.label,
                                        selected = uiState.project.composition.aspectRatio == preset,
                                        onClick = { viewModel.setAspectRatio(preset) },
                                        modifier = Modifier.weight(1f),
                                        testTagName = "aspect_${preset.name.lowercase()}"
                                    )
                                }
                            }
                        }

                        // FPS selector
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "FRAME RATE",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = StudioColors.TextMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(30, 60).forEach { fps ->
                                    ToolPillButton(
                                        label = "${fps} fps",
                                        selected = uiState.project.composition.fps == fps,
                                        onClick = { viewModel.setFps(fps) },
                                        modifier = Modifier.weight(1f),
                                        testTagName = "settings_fps_$fps"
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = StudioColors.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                        SettingsToggleMenuItem(
                            label = "Safe Guides",
                            checked = uiState.showSafeGuides,
                            onClick = { viewModel.toggleSafeGuides() },
                            testTagName = "toggle_safe_guides"
                        )
                        SettingsToggleMenuItem(
                            label = "Transparency Grid",
                            checked = uiState.showCheckerboard,
                            onClick = { viewModel.toggleCheckerboard() },
                            testTagName = "toggle_checkerboard"
                        )
                        SettingsToggleMenuItem(
                            label = "Smart Snapping",
                            checked = uiState.snappingEnabled,
                            onClick = { viewModel.toggleSnapping() },
                            testTagName = "toggle_snapping"
                        )
                        SettingsToggleMenuItem(
                            label = "Uniform Scale Lock",
                            checked = uiState.uniformScaleLock,
                            onClick = { viewModel.toggleUniformScaleLock() },
                            testTagName = "toggle_uniform_scale"
                        )

                        HorizontalDivider(color = StudioColors.BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.FitScreen, contentDescription = null, tint = StudioColors.TextSecondary, modifier = Modifier.size(16.dp))
                                    Text("Fit Canvas to Screen", style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextPrimary)
                                }
                            },
                            onClick = {
                                settingsMenuOpen = false
                                viewModel.resetStageView()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.Code, contentDescription = null, tint = StudioColors.TextSecondary, modifier = Modifier.size(16.dp))
                                    Text("Project JSON", style = MaterialTheme.typography.bodyMedium, color = StudioColors.TextPrimary)
                                }
                            },
                            onClick = {
                                settingsMenuOpen = false
                                viewModel.setJsonDialogVisible(true)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = StudioColors.DangerRed, modifier = Modifier.size(16.dp))
                                    Text("Reset Starter Scene", style = MaterialTheme.typography.bodyMedium, color = StudioColors.DangerRed)
                                }
                            },
                            onClick = {
                                settingsMenuOpen = false
                                viewModel.resetToStarterScene()
                            }
                        )
                    }
                }

                // Crisp Primary Export Button
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.AccentAmber)
                        .clickable(role = Role.Button) { viewModel.setExportDialogVisible(true) }
                        .padding(horizontal = if (isCompactWidth) 10.dp else 14.dp)
                        .testTag("action_export_modal"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FileUpload,
                        contentDescription = "Export project",
                        tint = StudioColors.BgDeep,
                        modifier = Modifier.size(15.dp)
                    )
                    if (!isCompactWidth) {
                        Text(
                            text = "Export",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = StudioColors.BgDeep,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleMenuItem(
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    testTagName: String
) {
    DropdownMenuItem(
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (checked) StudioColors.TextPrimary else StudioColors.TextSecondary
                )
                if (checked) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Enabled",
                        tint = StudioColors.AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        onClick = onClick,
        modifier = Modifier.testTag(testTagName)
    )
}
