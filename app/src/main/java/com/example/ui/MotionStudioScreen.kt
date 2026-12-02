package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.panels.EditInspectorPanel
import com.example.ui.panels.ExportModalDialog
import com.example.ui.panels.FxInspectorPanel
import com.example.ui.panels.LayersPanel
import com.example.ui.panels.MaskInspectorPanel
import com.example.ui.panels.MotionAssistantDrawer
import com.example.ui.panels.ProjectJsonDialog
import com.example.ui.panels.ProjectsDrawerDialog
import com.example.ui.panels.TimelinePanel
import com.example.ui.panels.TopToolbar
import com.example.ui.stage.StageCanvasPanel
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.ToolRailTab

@Composable
fun MotionStudioScreen(
    modifier: Modifier = Modifier,
    viewModel: StudioViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isSpaceHeld by remember { mutableStateOf(false) }
    var isShiftHeld by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.initializeWorkspace(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushAutoSaveImmediately(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Back gesture closes modals or active docked panel cleanly
    BackHandler(enabled = uiState.activeRailTab != null || uiState.showProjectsDialog || uiState.showJsonDialog) {
        when {
            uiState.showJsonDialog -> viewModel.setJsonDialogVisible(false)
            uiState.showProjectsDialog -> viewModel.setProjectsDialogVisible(false, context)
            uiState.activeRailTab != null -> viewModel.closeRailPanel()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.BgDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.key == Key.ShiftLeft || keyEvent.key == Key.ShiftRight) {
                    isShiftHeld = keyEvent.type == KeyEventType.KeyDown
                }
                if (keyEvent.key == Key.Spacebar) {
                    isSpaceHeld = keyEvent.type == KeyEventType.KeyDown
                }
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mod = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                when {
                    mod && keyEvent.key == Key.Z && keyEvent.isShiftPressed -> {
                        viewModel.redo()
                        true
                    }
                    mod && keyEvent.key == Key.Z -> {
                        viewModel.undo()
                        true
                    }
                    mod && keyEvent.key == Key.Y -> {
                        viewModel.redo()
                        true
                    }
                    keyEvent.isShiftPressed && keyEvent.key == Key.Z -> {
                        viewModel.resetStageView()
                        true
                    }
                    keyEvent.key == Key.Spacebar -> {
                        viewModel.togglePlayback()
                        true
                    }
                    keyEvent.key == Key.M && !mod -> {
                        viewModel.addMarkerAtCurrentFrame()
                        true
                    }
                    keyEvent.key == Key.V && !mod -> {
                        viewModel.setTool(StageTool.SELECT)
                        true
                    }
                    keyEvent.key == Key.Y && !mod -> {
                        viewModel.togglePivotTool()
                        true
                    }
                    keyEvent.key == Key.K && !mod -> {
                        viewModel.toggleMaskEditTool()
                        true
                    }
                    keyEvent.key == Key.P && !mod -> {
                        viewModel.togglePathTool()
                        true
                    }
                    keyEvent.key == Key.H && !mod -> {
                        viewModel.setTool(StageTool.PAN)
                        true
                    }
                    else -> false
                }
            }
    ) {
        // 1. Clean Minimal 52dp Top Bar
        TopToolbar(uiState = uiState, viewModel = viewModel)

        // 2. Canvas-First Workspace Body (Stage + Optional Single Docked Panel + 56dp Vertical Tool Rail + Spacious Bottom Timeline)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val totalHeight = maxHeight
            val totalWidth = maxWidth
            val isTabletOrWide = totalWidth >= 720.dp

            // Ensure Canvas Stage ALWAYS gets >= 60-65% of vertical height
            val maxTimelineHeight = (totalHeight * 0.38f).coerceAtLeast(210.dp)
            val minTimelineHeight = 196.dp
            val resolvedTimelineHeight = uiState.timelineHeightDp.dp.coerceIn(minTimelineHeight, maxTimelineHeight)
            val dockedPanelWidth = if (totalWidth >= 1040.dp) 360.dp else 324.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Upper Stage Area (Canvas + ONE Docked Panel + 56dp Right Vertical Tool Rail)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // Interactive Canvas Stage (unobstructed full width when no rail tab is open)
                        StageCanvasPanel(
                            uiState = uiState,
                            viewModel = viewModel,
                            isSpaceHeld = isSpaceHeld,
                            isShiftHeld = isShiftHeld,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )

                        // On Tablet/Landscape: Dock ONE panel cleanly beside the Canvas
                        if (isTabletOrWide) {
                            AnimatedVisibility(
                                visible = uiState.activeRailTab != null,
                                enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
                                exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut()
                            ) {
                                uiState.activeRailTab?.let { tab ->
                                    ActiveRailPanelContent(
                                        tab = tab,
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        modifier = Modifier
                                            .width(dockedPanelWidth)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }

                        // Far-Right Sleek 56dp Vertical Tool Rail
                        VerticalToolRail(
                            activeTab = uiState.activeRailTab,
                            onSelectTab = { tab -> viewModel.selectRailTab(context, tab) },
                            modifier = Modifier.fillMaxHeight()
                        )
                    }

                    // On Narrow Phone Screens (< 720dp): Present the single active panel as a clean overlay drawer beside the rail
                    if (!isTabletOrWide && uiState.activeRailTab != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(end = 56.dp)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable { viewModel.closeRailPanel() }
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width((totalWidth - 72.dp).coerceAtMost(340.dp))
                                    .fillMaxHeight()
                                    .clickable(enabled = false) {}
                            ) {
                                uiState.activeRailTab?.let { tab ->
                                    ActiveRailPanelContent(
                                        tab = tab,
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                // Subtle Resizable Horizontal Divider between Canvas Stage and Bottom Timeline
                TimelineHeightDragHandle(
                    onDragDeltaDp = { deltaDp -> viewModel.resizeTimelineHeightBy(-deltaDp) }
                )

                // Spacious Bottom Timeline Panel (Tracks | Speed Graph toggle)
                TimelinePanel(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(resolvedTimelineHeight)
                )
            }
        }
    }

    // Modals (unchanged behavior, zero engine mutation)
    if (uiState.showJsonDialog) {
        ProjectJsonDialog(
            initialJson = viewModel.exportProjectJson(),
            onDismiss = { viewModel.setJsonDialogVisible(false) },
            onApplyJson = { jsonText -> viewModel.importProjectJson(context, jsonText) },
            onCopied = { viewModel.postStatus("Project JSON copied") }
        )
    }

    if (uiState.showExportDialog) {
        ExportModalDialog(
            uiState = uiState,
            viewModel = viewModel
        )
    }

    if (uiState.showProjectsDialog) {
        ProjectsDrawerDialog(
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@Composable
private fun ActiveRailPanelContent(
    tab: ToolRailTab,
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    when (tab) {
        ToolRailTab.LAYERS -> LayersPanel(
            uiState = uiState,
            viewModel = viewModel,
            onClose = { viewModel.closeRailPanel() },
            modifier = modifier
        )
        ToolRailTab.EDIT -> EditInspectorPanel(
            uiState = uiState,
            viewModel = viewModel,
            onClose = { viewModel.closeRailPanel() },
            modifier = modifier
        )
        ToolRailTab.FX -> FxInspectorPanel(
            uiState = uiState,
            viewModel = viewModel,
            onClose = { viewModel.closeRailPanel() },
            modifier = modifier
        )
        ToolRailTab.MASK -> MaskInspectorPanel(
            uiState = uiState,
            viewModel = viewModel,
            onClose = { viewModel.closeRailPanel() },
            modifier = modifier
        )
        ToolRailTab.IDEAS -> MotionAssistantDrawer(
            uiState = uiState,
            viewModel = viewModel,
            modifier = modifier
        )
    }
}

@Composable
private fun VerticalToolRail(
    activeTab: ToolRailTab?,
    onSelectTab: (ToolRailTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(56.dp)
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("vertical_tool_rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ToolRailTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val icon = railTabIcon(tab)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) StudioColors.AccentAmberMuted else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (selected) StudioColors.AccentAmber.copy(alpha = 0.8f) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(role = Role.Tab) { onSelectTab(tab) }
                    .testTag("rail_tab_${tab.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = if (selected) StudioColors.AccentAmber else StudioColors.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) StudioColors.AccentAmber else StudioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun railTabIcon(tab: ToolRailTab): ImageVector = when (tab) {
    ToolRailTab.LAYERS -> Icons.Default.Layers
    ToolRailTab.EDIT -> Icons.Default.Tune
    ToolRailTab.FX -> Icons.Default.AutoAwesome
    ToolRailTab.MASK -> Icons.Default.CropFree
    ToolRailTab.IDEAS -> Icons.Default.Lightbulb
}

@Composable
private fun TimelineHeightDragHandle(
    onDragDeltaDp: (Float) -> Unit
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .background(StudioColors.SurfacePanel)
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaDp(with(density) { dragAmount.toDp().value })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(StudioColors.BorderStrong)
        )
    }
}
