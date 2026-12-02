package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.ToolPillButton
import com.example.ui.panels.BezierGraphEditor
import com.example.ui.panels.ExportModalDialog
import com.example.ui.panels.InspectorPanel
import com.example.ui.panels.LayersPanel
import com.example.ui.panels.MotionAssistantDrawer
import com.example.ui.panels.ProjectJsonDialog
import com.example.ui.panels.ProjectsDrawerDialog
import com.example.ui.panels.TimelinePanel
import com.example.ui.panels.TopToolbar
import com.example.ui.stage.StageCanvasPanel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.CompactSheetMode
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioViewModel

@Composable
fun MotionStudioScreen(
    viewModel: StudioViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isSpaceHeld by remember { mutableStateOf(false) }
    var isShiftHeld by remember { mutableStateOf(false) }

    // Auto-reopen last active project and load encrypted API key status on launch
    LaunchedEffect(Unit) {
        viewModel.initializeWorkspace(context)
    }

    // Immediate Auto-Save on Lifecycle ON_PAUSE so work is never lost if OS closes app
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.flushAutoSaveImmediately(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.BgDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
            .focusable()
            .onPreviewKeyEvent { event ->
                when (event.key) {
                    Key.ShiftLeft, Key.ShiftRight -> {
                        isShiftHeld = event.type == KeyEventType.KeyDown
                        false
                    }
                    Key.Z -> {
                        if (event.type == KeyEventType.KeyDown) {
                            when {
                                event.isCtrlPressed && event.isShiftPressed -> {
                                    viewModel.redo()
                                    true
                                }
                                event.isCtrlPressed -> {
                                    viewModel.undo()
                                    true
                                }
                                event.isShiftPressed -> {
                                    viewModel.resetStageView()
                                    true
                                }
                                else -> false
                            }
                        } else false
                    }
                    Key.Y -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (event.isCtrlPressed) {
                                viewModel.redo()
                            } else {
                                viewModel.togglePivotTool()
                            }
                            true
                        } else false
                    }
                    Key.Spacebar -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (!isSpaceHeld) {
                                isSpaceHeld = true
                                viewModel.togglePlayback()
                            }
                            true
                        } else if (event.type == KeyEventType.KeyUp) {
                            isSpaceHeld = false
                            true
                        } else false
                    }
                    Key.DirectionLeft -> {
                        if (event.type == KeyEventType.KeyDown) {
                            viewModel.stepFrame(-1)
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (event.type == KeyEventType.KeyDown) {
                            viewModel.stepFrame(1)
                            true
                        } else false
                    }
                    Key.M -> {
                        if (event.type == KeyEventType.KeyDown) {
                            viewModel.addMarkerAtCurrentFrame()
                            true
                        } else false
                    }
                    Key.K -> {
                        if (event.type == KeyEventType.KeyDown) {
                            viewModel.toggleMaskEditTool()
                            true
                        } else false
                    }
                    Key.V -> {
                        if (event.type == KeyEventType.KeyDown) {
                            viewModel.setTool(StageTool.SELECT)
                            true
                        } else false
                    }
                    Key.H -> {
                        if (event.type == KeyEventType.KeyDown) {
                            viewModel.setTool(StageTool.PAN)
                            true
                        } else false
                    }
                    Key.Delete, Key.Backspace -> {
                        if (event.type == KeyEventType.KeyDown && uiState.selectedKeyframe != null) {
                            viewModel.deleteSelectedKeyframe()
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        val isExpandedDesktop = maxWidth >= 820.dp

        if (isExpandedDesktop) {
            // Spacious Pro Multi-Panel Tablet / Wide Workspace with Resizable & Collapsible Side Panels
            Column(modifier = Modifier.fillMaxSize()) {
                TopToolbar(uiState = uiState, viewModel = viewModel)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // Left Resizable / Collapsible Layers Panel
                    if (!uiState.isLeftPanelCollapsed) {
                        LayersPanel(
                            uiState = uiState,
                            viewModel = viewModel,
                            modifier = Modifier
                                .width(uiState.leftPanelWidthDp.dp)
                                .fillMaxHeight()
                        )
                    }
                    VerticalPanelSplitter(
                        collapsed = uiState.isLeftPanelCollapsed,
                        collapseIcon = if (uiState.isLeftPanelCollapsed) Icons.Default.ChevronRight else Icons.Default.ChevronLeft,
                        contentDescription = if (uiState.isLeftPanelCollapsed) "Expand layers panel" else "Collapse layers panel",
                        onToggleCollapse = { viewModel.toggleLeftPanelCollapsed() },
                        onDragDeltaDp = { deltaDp ->
                            if (!uiState.isLeftPanelCollapsed) viewModel.resizeLeftPanelBy(deltaDp)
                        },
                        density = density,
                        testTagName = "splitter_left_panel"
                    )

                    // Center Interactive Stage
                    StageCanvasPanel(
                        uiState = uiState,
                        viewModel = viewModel,
                        isSpaceHeld = isSpaceHeld,
                        isShiftHeld = isShiftHeld,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )

                    // Right Resizable / Collapsible Inspector Panel
                    VerticalPanelSplitter(
                        collapsed = uiState.isRightPanelCollapsed,
                        collapseIcon = if (uiState.isRightPanelCollapsed) Icons.Default.ChevronLeft else Icons.Default.ChevronRight,
                        contentDescription = if (uiState.isRightPanelCollapsed) "Expand inspector panel" else "Collapse inspector panel",
                        onToggleCollapse = { viewModel.toggleRightPanelCollapsed() },
                        onDragDeltaDp = { deltaDp ->
                            if (!uiState.isRightPanelCollapsed) viewModel.resizeRightPanelBy(-deltaDp)
                        },
                        density = density,
                        testTagName = "splitter_right_panel"
                    )
                    if (!uiState.isRightPanelCollapsed) {
                        InspectorPanel(
                            uiState = uiState,
                            viewModel = viewModel,
                            modifier = Modifier
                                .width(uiState.rightPanelWidthDp.dp)
                                .fillMaxHeight()
                        )
                    }

                    // Optional Collapsible Right-Hand AI Motion Ideas Drawer (collapsed by default)
                    AnimatedVisibility(
                        visible = uiState.isAssistantDrawerOpen,
                        enter = slideInHorizontally(initialOffsetX = { it }),
                        exit = slideOutHorizontally(targetOffsetX = { it })
                    ) {
                        MotionAssistantDrawer(
                            uiState = uiState,
                            viewModel = viewModel,
                            modifier = Modifier
                                .width(316.dp)
                                .fillMaxHeight()
                        )
                    }
                }

                // Horizontal Splitter to Resize Timeline Height
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .background(StudioColors.BgDeep)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { (-dragAmount).toDp().value }
                                viewModel.resizeTimelineHeightBy(deltaDp)
                            }
                        }
                        .testTag("splitter_timeline_height"),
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

                val targetTimelineH = if (uiState.isGraphDrawerOpen) {
                    (uiState.timelineHeightDp + 150f).coerceAtMost(480f)
                } else {
                    uiState.timelineHeightDp
                }
                TimelinePanel(
                    uiState = uiState,
                    viewModel = viewModel,
                    headerWidth = 180.dp,
                    showInlineGraphDrawer = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(targetTimelineH.dp)
                )
            }
        } else {
            // Compact / Phone Adaptive Workspace: Canvas Stage + Timeline ALWAYS Maximized,
            // with fast toggleable overlay sheets for Layers, Inspector, and Bezier Graph.
            Column(modifier = Modifier.fillMaxSize()) {
                TopToolbar(uiState = uiState, viewModel = viewModel)

                // Maximized Canvas Stage on top
                StageCanvasPanel(
                    uiState = uiState,
                    viewModel = viewModel,
                    isSpaceHeld = isSpaceHeld,
                    isShiftHeld = isShiftHeld,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.47f)
                )

                // Fast Sheet Toggle Strip (Layers / Inspector / Bezier) + Active Layer Indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.BorderSubtle)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ToolPillButton(
                        label = "Layers",
                        icon = Icons.Default.Layers,
                        selected = uiState.compactSheetMode == CompactSheetMode.LAYERS,
                        accentColor = StudioColors.AccentAmber,
                        onClick = { viewModel.toggleCompactSheet(CompactSheetMode.LAYERS) },
                        modifier = Modifier.weight(1f),
                        testTagName = "compact_sheet_layers"
                    )
                    ToolPillButton(
                        label = "Inspector",
                        icon = Icons.Default.Tune,
                        selected = uiState.compactSheetMode == CompactSheetMode.INSPECTOR,
                        accentColor = StudioColors.AccentAmber,
                        onClick = { viewModel.toggleCompactSheet(CompactSheetMode.INSPECTOR) },
                        modifier = Modifier.weight(1f),
                        testTagName = "compact_sheet_inspector"
                    )
                    ToolPillButton(
                        label = "Bezier",
                        icon = Icons.Default.ShowChart,
                        selected = uiState.compactSheetMode == CompactSheetMode.GRAPH,
                        accentColor = StudioColors.AccentCyan,
                        onClick = { viewModel.toggleCompactSheet(CompactSheetMode.GRAPH) },
                        modifier = Modifier.weight(1f),
                        testTagName = "compact_sheet_graph"
                    )
                }

                // Maximized Multi-Track Timeline always visible beneath Stage
                TimelinePanel(
                    uiState = uiState,
                    viewModel = viewModel,
                    headerWidth = 132.dp,
                    showInlineGraphDrawer = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.53f)
                )
            }

            // Fast Toggleable Bottom Sheet for Layers / Inspector / Bezier Graph on Compact Screens
            AnimatedVisibility(
                visible = uiState.compactSheetMode != CompactSheetMode.NONE,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { viewModel.closeCompactSheet() }
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.62f)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(StudioColors.SurfacePanel)
                            .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* absorb clicks inside sheet */ }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioColors.SurfaceElevated)
                                .border(1.dp, StudioColors.BorderSubtle)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    CompactSheetMode.LAYERS,
                                    CompactSheetMode.INSPECTOR,
                                    CompactSheetMode.GRAPH
                                ).forEach { mode ->
                                    ToolPillButton(
                                        label = mode.label,
                                        selected = uiState.compactSheetMode == mode,
                                        accentColor = if (mode == CompactSheetMode.GRAPH) StudioColors.AccentCyan else StudioColors.AccentAmber,
                                        onClick = { viewModel.toggleCompactSheet(mode) }
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(StudioColors.SurfaceControl)
                                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                                    .clickable { viewModel.closeCompactSheet() }
                                    .testTag("compact_sheet_close"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close panel sheet",
                                    tint = StudioColors.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when (uiState.compactSheetMode) {
                                CompactSheetMode.LAYERS -> LayersPanel(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                                CompactSheetMode.INSPECTOR -> InspectorPanel(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                                CompactSheetMode.GRAPH -> BezierGraphEditor(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                                CompactSheetMode.NONE -> Unit
                            }
                        }
                    }
                }
            }
        }

        // Compact / Handheld collapsible right-hand overlay drawer (collapsed by default)
        if (!isExpandedDesktop && uiState.isAssistantDrawerOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { viewModel.setAssistantDrawerOpen(false) }
            ) {
                MotionAssistantDrawer(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.9f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks inside drawer */ }
                )
            }
        }
    }

    if (uiState.showProjectsDialog) {
        ProjectsDrawerDialog(
            uiState = uiState,
            viewModel = viewModel
        )
    }

    if (uiState.showJsonDialog) {
        val snapshotJson = remember(uiState.project) { viewModel.exportProjectJson() }
        ProjectJsonDialog(
            initialJson = snapshotJson,
            onDismiss = { viewModel.setJsonDialogVisible(false) },
            onApplyJson = { viewModel.importProjectJson(context, it) },
            onCopied = { viewModel.postStatus("Project JSON copied") }
        )
    }

    if (uiState.showExportDialog) {
        ExportModalDialog(
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@Composable
private fun VerticalPanelSplitter(
    collapsed: Boolean,
    collapseIcon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onToggleCollapse: () -> Unit,
    onDragDeltaDp: (Float) -> Unit,
    density: androidx.compose.ui.unit.Density,
    testTagName: String
) {
    Box(
        modifier = Modifier
            .width(14.dp)
            .fillMaxHeight()
            .background(StudioColors.BgDeep)
            .pointerInput(collapsed) {
                if (collapsed) return@pointerInput
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val deltaDp = with(density) { dragAmount.toDp().value }
                    onDragDeltaDp(deltaDp)
                }
            }
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(StudioColors.BorderSubtle)
        )
        Box(
            modifier = Modifier
                .size(width = 14.dp, height = 42.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(StudioColors.SurfaceElevated)
                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(3.dp))
                .clickable(onClick = onToggleCollapse),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = collapseIcon,
                contentDescription = contentDescription,
                tint = StudioColors.TextSecondary,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}
