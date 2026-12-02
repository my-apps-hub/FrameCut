package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AspectRatioPreset
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

@Composable
fun TopToolbar(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Brand wordmark (crisp broadcast label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height(16.dp)
                    .background(StudioColors.AccentAmber)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "FRAMECUT",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.2.sp,
                color = StudioColors.TextPrimary
            )
        }

        ToolPillButton(
            label = "Projects",
            icon = Icons.Default.FolderOpen,
            selected = uiState.showProjectsDialog,
            accentColor = StudioColors.AccentAmber,
            onClick = { viewModel.setProjectsDialogVisible(true, context) },
            testTagName = "action_projects_drawer"
        )

        ToolbarDivider()

        // Aspect Ratio Switcher
        AspectRatioPreset.entries.forEach { preset ->
            ToolPillButton(
                label = preset.label,
                selected = uiState.project.composition.aspectRatio == preset,
                onClick = { viewModel.setAspectRatio(preset) },
                testTagName = "aspect_${preset.name.lowercase()}"
            )
        }

        ToolbarDivider()

        // Direct Manipulation Tools (Select / Pivot / Pan)
        ToolPillButton(
            label = "Select",
            icon = Icons.Default.NearMe,
            selected = uiState.activeTool == StageTool.SELECT,
            onClick = { viewModel.setTool(StageTool.SELECT) },
            testTagName = "tool_select"
        )
        ToolPillButton(
            label = "Pivot (Y)",
            icon = Icons.Default.CenterFocusStrong,
            selected = uiState.activeTool == StageTool.PIVOT,
            accentColor = StudioColors.AccentCyan,
            onClick = { viewModel.togglePivotTool() },
            testTagName = "tool_pivot"
        )
        ToolPillButton(
            label = "Mask (K)",
            icon = Icons.Default.CropFree,
            selected = uiState.activeTool == StageTool.MASK,
            accentColor = StudioColors.AccentCyan,
            onClick = { viewModel.toggleMaskEditTool() },
            testTagName = "tool_mask"
        )
        ToolPillButton(
            label = "Pan",
            icon = Icons.Default.PanTool,
            selected = uiState.activeTool == StageTool.PAN,
            onClick = { viewModel.setTool(StageTool.PAN) },
            testTagName = "tool_pan"
        )
        CompactIconToggle(
            icon = Icons.Default.Link,
            contentDescription = "Lock uniform scale aspect ratio (Shift)",
            selected = uiState.uniformScaleLock,
            accentColor = StudioColors.AccentAmber,
            onClick = { viewModel.toggleUniformScaleLock() },
            testTagName = "toggle_uniform_scale"
        )

        ToolbarDivider()

        // Stage Overlays: Safe Guides, Checkerboard, Snapping
        CompactIconToggle(
            icon = Icons.Default.CropFree,
            contentDescription = "Toggle Title and Action Safe Guides",
            selected = uiState.showSafeGuides,
            accentColor = StudioColors.AccentCyan,
            onClick = { viewModel.toggleSafeGuides() },
            testTagName = "toggle_safe_guides"
        )
        CompactIconToggle(
            icon = Icons.Default.Grid4x4,
            contentDescription = "Toggle Transparent Checkerboard",
            selected = uiState.showCheckerboard,
            accentColor = StudioColors.AccentCyan,
            onClick = { viewModel.toggleCheckerboard() },
            testTagName = "toggle_checkerboard"
        )
        CompactIconToggle(
            icon = Icons.Default.OpenWith,
            contentDescription = "Toggle Smart Snapping",
            selected = uiState.snappingEnabled,
            accentColor = StudioColors.AccentAmber,
            onClick = { viewModel.toggleSnapping() },
            testTagName = "toggle_snapping"
        )

        ToolbarDivider()

        // Stage Zoom Controls
        CompactIconToggle(
            icon = Icons.Default.ZoomOut,
            contentDescription = "Zoom out stage",
            selected = false,
            onClick = { viewModel.adjustStageZoom(0.8f) },
            testTagName = "zoom_out"
        )
        ToolPillButton(
            label = "${(uiState.stageZoom * 100).toInt()}%",
            selected = false,
            onClick = { viewModel.resetStageView() },
            testTagName = "zoom_reset"
        )
        CompactIconToggle(
            icon = Icons.Default.ZoomIn,
            contentDescription = "Zoom in stage",
            selected = false,
            onClick = { viewModel.adjustStageZoom(1.25f) },
            testTagName = "zoom_in"
        )
        CompactIconToggle(
            icon = Icons.Default.FitScreen,
            contentDescription = "Fit stage to viewport",
            selected = false,
            onClick = { viewModel.resetStageView() },
            testTagName = "zoom_fit"
        )

        ToolbarDivider()

        // Undo / Redo (50-step history) / Project JSON / Export / Ideas / Reset
        CompactIconToggle(
            icon = Icons.AutoMirrored.Filled.Undo,
            contentDescription = "Undo (Ctrl+Z)",
            selected = uiState.canUndo,
            accentColor = StudioColors.TextPrimary,
            onClick = { viewModel.undo() },
            testTagName = "action_undo"
        )
        CompactIconToggle(
            icon = Icons.AutoMirrored.Filled.Redo,
            contentDescription = "Redo (Ctrl+Shift+Z)",
            selected = uiState.canRedo,
            accentColor = StudioColors.TextPrimary,
            onClick = { viewModel.redo() },
            testTagName = "action_redo"
        )
        ToolPillButton(
            label = "JSON",
            icon = Icons.Default.Code,
            selected = uiState.showJsonDialog,
            accentColor = StudioColors.AccentCyan,
            onClick = { viewModel.setJsonDialogVisible(true) },
            testTagName = "action_project_json"
        )
        ToolPillButton(
            label = "Export",
            icon = Icons.Default.FileUpload,
            selected = uiState.showExportDialog || uiState.isExporting,
            accentColor = StudioColors.AccentAmber,
            onClick = { viewModel.setExportDialogVisible(true) },
            testTagName = "action_export_modal"
        )
        ToolPillButton(
            label = "Ideas",
            icon = Icons.Default.Lightbulb,
            selected = uiState.isAssistantDrawerOpen,
            accentColor = StudioColors.AccentCyan,
            onClick = { viewModel.toggleAssistantDrawer(context) },
            testTagName = "action_ideas_drawer"
        )
        CompactIconToggle(
            icon = Icons.Default.RestartAlt,
            contentDescription = "Reset starter composition",
            selected = false,
            onClick = { viewModel.resetToStarterScene() },
            testTagName = "action_reset_scene"
        )
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(22.dp)
            .background(StudioColors.BorderStrong)
    )
}
