package com.example.ui.panels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ArabicTextEngine
import com.example.engine.OffscreenEffectsEngine
import com.example.model.AnimatableProperty
import com.example.model.AudioTrackConfig
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.TimelineMarker
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.ToolPillButton
import com.example.ui.components.formatTimecode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun TimelinePanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    headerWidth: Dp = 176.dp,
    showInlineGraphDrawer: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val comp = uiState.project.composition
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val density = LocalDensity.current
    val pxPerFrame = uiState.timelineZoomPxPerFrame * density.density
    val trackTotalWidthDp = with(density) { ((comp.durationFrames + 12) * pxPerFrame).toDp() }
    val layersTopToBottom = remember(uiState.project.layers) { uiState.project.layers.asReversed() }
    val selectedMarker = remember(uiState.project.markers, uiState.selectedMarkerId) {
        uiState.project.markers.firstOrNull { it.id == uiState.selectedMarkerId }
    }

    // Android Storage Access Framework (SAF) zero-permission audio document picker
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudio(context, uri)
        }
    }

    Column(
        modifier = modifier
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .testTag("timeline_panel")
    ) {
        // Transport, Audio Import, Marker & Keyframe Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.SurfaceElevated)
                .border(1.dp, StudioColors.BorderSubtle)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CompactIconToggle(
                icon = Icons.Default.SkipPrevious,
                contentDescription = "Step back one frame",
                selected = false,
                onClick = { viewModel.stepFrame(-1) },
                testTagName = "timeline_step_back"
            )
            CompactIconToggle(
                icon = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "Play or pause timeline",
                selected = uiState.isPlaying,
                accentColor = StudioColors.AccentAmber,
                onClick = { viewModel.togglePlayback() },
                testTagName = "timeline_play_pause"
            )
            CompactIconToggle(
                icon = Icons.Default.SkipNext,
                contentDescription = "Step forward one frame",
                selected = false,
                onClick = { viewModel.stepFrame(1) },
                testTagName = "timeline_step_forward"
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.BgDeep)
                    .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${formatTimecode(uiState.currentFrame, comp.fps)}  F${uiState.currentFrame}/${comp.durationFrames}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    color = StudioColors.AccentAmber
                )
            }

            ToolPillButton(
                label = "${comp.fps}fps",
                selected = comp.fps == 60,
                accentColor = StudioColors.AccentCyan,
                onClick = { viewModel.setFps(if (comp.fps == 30) 60 else 30) },
                testTagName = "timeline_fps_toggle"
            )

            ToolPillButton(
                label = "-30f",
                selected = false,
                onClick = { viewModel.setDurationFrames(comp.durationFrames - 30) }
            )
            ToolPillButton(
                label = "+30f",
                selected = false,
                onClick = { viewModel.setDurationFrames(comp.durationFrames + 30) }
            )

            // Import Local Audio (SAF)
            ToolPillButton(
                label = if (uiState.isDecodingAudio) "Decoding..." else "Import Audio",
                icon = Icons.Default.AudioFile,
                selected = uiState.project.audioTrack.hasAudio,
                accentColor = StudioColors.AccentCyan,
                onClick = {
                    audioPickerLauncher.launch(
                        arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/m4a", "audio/aac", "audio/*")
                    )
                },
                testTagName = "import_audio_button"
            )

            // Add Manual Beat Marker (M hotkey)
            ToolPillButton(
                label = "Marker (M)",
                icon = Icons.Default.BookmarkAdd,
                selected = selectedMarker != null,
                accentColor = StudioColors.AccentAmber,
                onClick = { viewModel.addMarkerAtCurrentFrame() },
                testTagName = "add_marker_button"
            )

            // Keyframe Copy / Paste / Delete
            if (uiState.selectedKeyframe != null) {
                CompactIconToggle(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Copy selected keyframe",
                    selected = false,
                    onClick = { viewModel.copySelectedKeyframe() },
                    testTagName = "kf_copy_button"
                )
                CompactIconToggle(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Delete selected keyframe",
                    selected = false,
                    accentColor = StudioColors.PlayheadRed,
                    onClick = { viewModel.deleteSelectedKeyframe() },
                    testTagName = "kf_delete_button"
                )
            }
            if (uiState.clipboardKeyframe != null) {
                CompactIconToggle(
                    icon = Icons.Default.ContentPaste,
                    contentDescription = "Paste copied keyframe at playhead",
                    selected = true,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.pasteKeyframeAtPlayhead() },
                    testTagName = "kf_paste_button"
                )
            }

            CompactIconToggle(
                icon = Icons.Default.ZoomOut,
                contentDescription = "Zoom out timeline",
                selected = false,
                onClick = { viewModel.setTimelineZoom(uiState.timelineZoomPxPerFrame * 0.8f) }
            )
            CompactIconToggle(
                icon = Icons.Default.ZoomIn,
                contentDescription = "Zoom in timeline",
                selected = false,
                onClick = { viewModel.setTimelineZoom(uiState.timelineZoomPxPerFrame * 1.25f) }
            )

            if (showInlineGraphDrawer) {
                ToolPillButton(
                    label = "Bezier Graph",
                    icon = Icons.Default.ShowChart,
                    selected = uiState.isGraphDrawerOpen,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.toggleGraphDrawer() },
                    testTagName = "toggle_bezier_graph_drawer"
                )
            }
        }

        // Inline Selected Marker Editor Bar (Rename / Jump / Delete)
        if (selectedMarker != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.BgDeep)
                    .border(1.dp, StudioColors.AccentCyan.copy(alpha = 0.45f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "MARKER F${selectedMarker.frame}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.AccentCyan
                )
                BasicTextField(
                    value = selectedMarker.label,
                    onValueChange = { viewModel.renameMarker(selectedMarker.id, it) },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = StudioColors.TextPrimary
                    ),
                    cursorBrush = SolidColor(StudioColors.AccentCyan),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.SurfaceElevated)
                        .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("marker_label_input")
                )
                ToolPillButton(
                    label = "Go To",
                    selected = false,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.setCurrentFrame(selectedMarker.frame) }
                )
                CompactIconToggle(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Delete selected marker",
                    selected = false,
                    accentColor = StudioColors.PlayheadRed,
                    onClick = { viewModel.deleteMarker(selectedMarker.id) },
                    testTagName = "delete_marker_button"
                )
                CompactIconToggle(
                    icon = Icons.Default.Close,
                    contentDescription = "Dismiss marker editor",
                    selected = false,
                    onClick = { viewModel.selectMarker(null) }
                )
            }
        }

        // Expandable Cubic-Bezier Graph Editor Drawer
        if (showInlineGraphDrawer && uiState.isGraphDrawerOpen) {
            BezierGraphEditor(
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            )
        }

        // Time Ruler + Draggable Beat Markers Row (36dp ergonomic scrubbing & 2-finger horizontal pinch-zoom)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(StudioColors.BgDeep)
                .border(1.dp, StudioColors.BorderSubtle)
        ) {
            Box(
                modifier = Modifier
                    .width(headerWidth)
                    .fillMaxHeight()
                    .background(StudioColors.SurfacePanel)
                    .border(1.dp, StudioColors.BorderSubtle)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "RULER · ${uiState.project.markers.size} MK",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.TextMuted
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(horizontalScroll)
            ) {
                val latestZoom by rememberUpdatedState(uiState.timelineZoomPxPerFrame)
                TimeRulerCanvas(
                    durationFrames = comp.durationFrames,
                    fps = comp.fps,
                    currentFrame = uiState.currentFrame,
                    markers = uiState.project.markers,
                    selectedMarkerId = uiState.selectedMarkerId,
                    pxPerFrame = pxPerFrame,
                    onScrubFrame = { f ->
                        viewModel.pause()
                        viewModel.setCurrentFrame(f, snapToMarkers = true)
                    },
                    onPinchZoomFactor = { factor ->
                        viewModel.setTimelineZoom(latestZoom * factor)
                    },
                    onSelectMarker = { id ->
                        viewModel.selectMarker(id)
                        uiState.project.markers.firstOrNull { it.id == id }?.let { mk ->
                            viewModel.setCurrentFrame(mk.frame)
                        }
                    },
                    onDragMarkerStart = { viewModel.beginContinuousEdit() },
                    onDragMarkerFrame = { id, frame -> viewModel.moveMarkerFrame(id, frame, recordUndo = false) },
                    onDragMarkerEnd = { viewModel.endContinuousEdit() },
                    modifier = Modifier
                        .width(trackTotalWidthDp)
                        .fillMaxHeight()
                )
            }
        }

        // Pinned Audio Waveform Track (Always pinned to top of Timeline tracks!)
        AudioWaveformTrackRow(
            audio = uiState.project.audioTrack,
            isDecoding = uiState.isDecodingAudio,
            fps = comp.fps,
            currentFrame = uiState.currentFrame,
            markers = uiState.project.markers,
            pxPerFrame = pxPerFrame,
            headerWidth = headerWidth,
            trackTotalWidthDp = trackTotalWidthDp,
            horizontalScroll = horizontalScroll,
            onImportClick = {
                audioPickerLauncher.launch(
                    arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/m4a", "audio/aac", "audio/*")
                )
            },
            onToggleMute = { viewModel.toggleAudioMute() },
            onVolumeChange = { viewModel.setAudioVolume(it) },
            onClearAudio = { viewModel.clearAudioTrack() }
        )

        // Multi-Track Keyframe Lanes
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(verticalScroll)
        ) {
            layersTopToBottom.forEach { layer ->
                val isExpanded = layer.id in uiState.expandedLayerIds
                val isSelected = layer.id == uiState.selectedLayerId

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .background(if (isSelected) StudioColors.SurfaceControl else StudioColors.SurfacePanel)
                        .border(0.5.dp, StudioColors.BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .width(headerWidth)
                            .fillMaxHeight()
                            .border(0.5.dp, StudioColors.BorderSubtle)
                            .clickable { viewModel.selectLayer(layer.id) }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { viewModel.toggleLayerExpanded(layer.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                contentDescription = "Expand track",
                                tint = StudioColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = layer.name,
                            fontSize = 11.sp,
                            color = if (isSelected) StudioColors.AccentAmber else StudioColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(StudioColors.BgDeep.copy(alpha = 0.65f))
                            .horizontalScroll(horizontalScroll)
                    ) {
                        val allFrames = remember(layer.tracks) {
                            layer.tracks.values.flatten().map { it.frame }.distinct()
                        }
                        Canvas(
                            modifier = Modifier
                                .width(trackTotalWidthDp)
                                .fillMaxHeight()
                        ) {
                            val leadPadPx = 8.dp.toPx()
                            val barW = comp.durationFrames * pxPerFrame
                            drawRect(
                                color = if (isSelected) StudioColors.AccentAmberMuted else StudioColors.SurfaceElevated,
                                topLeft = Offset(leadPadPx, 6.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(barW, size.height - 12.dp.toPx())
                            )
                            // Marker guide hairlines
                            uiState.project.markers.forEach { mk ->
                                val mx = mk.frame * pxPerFrame + leadPadPx
                                drawLine(
                                    StudioColors.AccentCyan.copy(alpha = 0.25f),
                                    Offset(mx, 0f),
                                    Offset(mx, size.height),
                                    1.dp.toPx()
                                )
                            }
                            val midY = size.height * 0.5f
                            allFrames.forEach { f ->
                                drawCircle(
                                    color = StudioColors.AccentAmber.copy(alpha = 0.75f),
                                    radius = 3.dp.toPx(),
                                    center = Offset(f * pxPerFrame + leadPadPx, midY)
                                )
                            }
                            val playX = uiState.currentFrame * pxPerFrame + leadPadPx
                            drawLine(StudioColors.PlayheadRed, Offset(playX, 0f), Offset(playX, size.height), 1.2.dp.toPx())
                        }
                    }
                }

                if (isExpanded) {
                    val properties = exposePropertiesForLayer(layer)
                    properties.forEach { prop ->
                        PropertyTrackRow(
                            layer = layer,
                            property = prop,
                            uiState = uiState,
                            viewModel = viewModel,
                            headerWidth = headerWidth,
                            trackTotalWidthDp = trackTotalWidthDp,
                            pxPerFrame = pxPerFrame,
                            horizontalScroll = horizontalScroll
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AudioWaveformTrackRow(
    audio: AudioTrackConfig,
    isDecoding: Boolean,
    fps: Int,
    currentFrame: Int,
    markers: List<TimelineMarker>,
    pxPerFrame: Float,
    headerWidth: Dp,
    trackTotalWidthDp: Dp,
    horizontalScroll: androidx.compose.foundation.ScrollState,
    onImportClick: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onClearAudio: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(StudioColors.SurfacePanel)
            .border(0.8.dp, StudioColors.BorderStrong)
            .testTag("audio_waveform_track")
    ) {
        // Left Audio Track Controls (Name / Mute / Volume / Remove)
        Column(
            modifier = Modifier
                .width(headerWidth)
                .fillMaxHeight()
                .background(StudioColors.SurfaceElevated)
                .border(0.5.dp, StudioColors.BorderSubtle)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.Center
        ) {
            if (!audio.hasAudio && !isDecoding) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onImportClick),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = StudioColors.AccentCyan, modifier = Modifier.size(13.dp))
                    Text(
                        text = "AUDIO · TAP TO LOAD",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = StudioColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (audio.muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Mute or unmute audio",
                        tint = if (audio.muted) StudioColors.PlayheadRed else StudioColors.AccentCyan,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(onClick = onToggleMute)
                            .padding(2.dp)
                            .testTag("audio_mute_toggle")
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (isDecoding) "Decoding..." else audio.displayName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = StudioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (audio.hasAudio) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove audio track",
                            tint = StudioColors.TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(onClick = onClearAudio)
                                .padding(2.dp)
                        )
                    }
                }
                if (audio.hasAudio) {
                    Slider(
                        value = audio.volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = if (audio.muted) StudioColors.TextMuted else StudioColors.AccentCyan,
                            activeTrackColor = if (audio.muted) StudioColors.BorderStrong else StudioColors.AccentCyan,
                            inactiveTrackColor = StudioColors.BgDeep
                        )
                    )
                }
            }
        }

        // Right Zoom-Synced Waveform Lane
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(StudioColors.BgDeep)
                .horizontalScroll(horizontalScroll)
        ) {
            Canvas(
                modifier = Modifier
                    .width(trackTotalWidthDp)
                    .fillMaxHeight()
            ) {
                val leadPadPx = 8.dp.toPx()
                val midY = size.height * 0.5f

                // Center zero-axis line
                drawLine(
                    color = StudioColors.BorderSubtle,
                    start = Offset(leadPadPx, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 0.8.dp.toPx()
                )

                // Draw zoom-synced PCM amplitude peak bars
                if (audio.hasAudio && audio.peaks.isNotEmpty() && audio.durationMs > 0L) {
                    val totalAudioFrames = (audio.durationMs / 1000f) * fps.coerceAtLeast(1)
                    val totalAudioPx = totalAudioFrames * pxPerFrame
                    val waveColor = if (audio.muted) {
                        StudioColors.TextMuted.copy(alpha = 0.35f)
                    } else {
                        StudioColors.AccentCyan.copy(alpha = 0.82f)
                    }

                    // Audio clip background region
                    drawRect(
                        color = StudioColors.AccentCyan.copy(alpha = if (audio.muted) 0.04f else 0.10f),
                        topLeft = Offset(leadPadPx, 3.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(totalAudioPx, size.height - 6.dp.toPx())
                    )

                    val maxHalfH = (size.height * 0.42f).coerceAtLeast(2f)
                    val peaks = audio.peaks
                    val stepPx = max(2f, totalAudioPx / peaks.size.toFloat())
                    for (i in peaks.indices) {
                        val x = leadPadPx + (i.toFloat() / peaks.size.toFloat()) * totalAudioPx
                        val amp = peaks[i].coerceIn(0.03f, 1f) * maxHalfH
                        drawLine(
                            color = waveColor,
                            start = Offset(x, midY - amp),
                            end = Offset(x, midY + amp),
                            strokeWidth = (stepPx * 0.65f).coerceIn(1.2f, 3.5f)
                        )
                    }
                }

                // Vertical marker guides
                markers.forEach { mk ->
                    val mx = mk.frame * pxPerFrame + leadPadPx
                    drawLine(
                        color = StudioColors.AccentAmber.copy(alpha = 0.5f),
                        start = Offset(mx, 0f),
                        end = Offset(mx, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Playhead line
                val playX = currentFrame * pxPerFrame + leadPadPx
                drawLine(StudioColors.PlayheadRed, Offset(playX, 0f), Offset(playX, size.height), 1.3.dp.toPx())
            }
        }
    }
}

private fun exposePropertiesForLayer(layer: MotionLayer): List<AnimatableProperty> = buildList {
    add(AnimatableProperty.POSITION_X)
    add(AnimatableProperty.POSITION_Y)
    add(AnimatableProperty.SCALE_X)
    add(AnimatableProperty.SCALE_Y)
    add(AnimatableProperty.ROTATION)
    add(AnimatableProperty.OPACITY)
    if (layer.type == LayerType.TEXT) {
        add(AnimatableProperty.TRACKING)
    }
    if (layer.type == LayerType.SHAPE) {
        if (layer.trimPath.enabled ||
            layer.tracks.containsKey(AnimatableProperty.TRIM_START) ||
            layer.tracks.containsKey(AnimatableProperty.TRIM_END) ||
            layer.tracks.containsKey(AnimatableProperty.TRIM_OFFSET)
        ) {
            add(AnimatableProperty.TRIM_START)
            add(AnimatableProperty.TRIM_END)
            add(AnimatableProperty.TRIM_OFFSET)
        }
    }
    if (layer.type != LayerType.NULL) {
        if (layer.glowEffect.enabled ||
            layer.tracks.containsKey(AnimatableProperty.GLOW_INTENSITY) ||
            layer.tracks.containsKey(AnimatableProperty.GLOW_RADIUS)
        ) {
            add(AnimatableProperty.GLOW_INTENSITY)
            add(AnimatableProperty.GLOW_RADIUS)
        }
        if (layer.mask.mode == MaskMode.BOX_WIPE ||
            layer.tracks.keys.any { it.name.startsWith("MASK_") }
        ) {
            add(AnimatableProperty.MASK_X)
            add(AnimatableProperty.MASK_Y)
            add(AnimatableProperty.MASK_WIDTH)
            add(AnimatableProperty.MASK_HEIGHT)
            add(AnimatableProperty.MASK_ROTATION)
            add(AnimatableProperty.MASK_FEATHER)
        }
        if (layer.sliceEffect.enabled || layer.tracks.containsKey(AnimatableProperty.SLICE_SPLIT_DISTANCE)) {
            add(AnimatableProperty.SLICE_SPLIT_DISTANCE)
            add(AnimatableProperty.SLICE_SLIDE_OFFSET)
        }
        if (layer.shatterEffect.enabled || layer.tracks.containsKey(AnimatableProperty.SHATTER_PROGRESS)) {
            add(AnimatableProperty.SHATTER_PROGRESS)
        }
    }
    if (layer.shakeEffect.enabled ||
        layer.tracks.containsKey(AnimatableProperty.SHAKE_AMPLITUDE) ||
        layer.tracks.containsKey(AnimatableProperty.SHAKE_ROTATION)
    ) {
        add(AnimatableProperty.SHAKE_AMPLITUDE)
        add(AnimatableProperty.SHAKE_ROTATION)
    }
}

@Composable
private fun PropertyTrackRow(
    layer: MotionLayer,
    property: AnimatableProperty,
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    headerWidth: Dp,
    trackTotalWidthDp: Dp,
    pxPerFrame: Float,
    horizontalScroll: androidx.compose.foundation.ScrollState
) {
    val isArabicTrackingLocked = property == AnimatableProperty.TRACKING && ArabicTextEngine.containsArabic(layer.text)
    val keyframes = layer.tracks[property].orEmpty()
    val hasKfHere = keyframes.any { it.frame == uiState.currentFrame }
    val latestKfs by rememberUpdatedState(keyframes)
    val latestPxPerFrame by rememberUpdatedState(pxPerFrame)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(StudioColors.BgDeep)
            .border(0.5.dp, StudioColors.BorderSubtle.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .width(headerWidth)
                .fillMaxHeight()
                .background(StudioColors.SurfacePanel.copy(alpha = 0.9f))
                .border(0.5.dp, StudioColors.BorderSubtle)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clickable(enabled = !isArabicTrackingLocked) {
                        viewModel.togglePropertyStopwatch(layer.id, property)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (keyframes.isNotEmpty()) Icons.Filled.Timer else Icons.Outlined.Timer,
                    contentDescription = "Toggle animation track",
                    tint = when {
                        isArabicTrackingLocked -> StudioColors.TextMuted.copy(alpha = 0.35f)
                        keyframes.isNotEmpty() -> StudioColors.AccentCyan
                        else -> StudioColors.TextMuted
                    },
                    modifier = Modifier.size(13.dp)
                )
            }

            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isArabicTrackingLocked) "${property.shortLabel} (RTL 0)" else property.shortLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = if (isArabicTrackingLocked) StudioColors.TextMuted else StudioColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (!isArabicTrackingLocked) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "Previous keyframe",
                    tint = StudioColors.TextMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { viewModel.jumpToAdjacentKeyframe(layer.id, property, forward = false) }
                )
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { viewModel.toggleKeyframeAtCurrentFrame(layer.id, property) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hasKfHere) "◆" else "◇",
                        fontSize = 12.sp,
                        color = if (hasKfHere) StudioColors.AccentAmber else StudioColors.TextMuted
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Next keyframe",
                    tint = StudioColors.TextMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { viewModel.jumpToAdjacentKeyframe(layer.id, property, forward = true) }
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(horizontalScroll)
        ) {
            val density = LocalDensity.current
            val leadPadPx = with(density) { 8.dp.toPx() }
            // Generous 48dp invisible touch hit-target around keyframe diamonds
            val kfHitRadiusPx = with(density) { 48.dp.toPx() }
            Canvas(
                modifier = Modifier
                    .width(trackTotalWidthDp)
                    .fillMaxHeight()
                    .pointerInput(layer.id, property) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val kfs = latestKfs
                            val ppf = latestPxPerFrame
                            val downX = down.position.x

                            val hitKf = kfs.minByOrNull { abs((it.frame * ppf + leadPadPx) - downX) }
                                ?.takeIf { abs((it.frame * ppf + leadPadPx) - downX) <= kfHitRadiusPx }

                            if (hitKf != null) {
                                viewModel.selectKeyframe(layer.id, property, hitKf.id)
                                viewModel.beginContinuousEdit()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.pressed } ?: break
                                    change.consume()
                                    val targetFrame = ((change.position.x - leadPadPx) / ppf).roundToInt()
                                    viewModel.moveKeyframeFrame(layer.id, property, hitKf.id, targetFrame, recordUndo = false)
                                }
                                viewModel.endContinuousEdit()
                            } else {
                                for (i in 0 until kfs.lastIndex) {
                                    val x0 = kfs[i].frame * ppf + leadPadPx
                                    val x1 = kfs[i + 1].frame * ppf + leadPadPx
                                    if (downX in x0..x1) {
                                        viewModel.selectBezierSpan(
                                            layerId = layer.id,
                                            property = property,
                                            startKfId = kfs[i].id,
                                            endKfId = kfs[i + 1].id,
                                            openGraph = true
                                        )
                                        break
                                    }
                                }
                            }
                        }
                    }
            ) {
                val midY = size.height * 0.5f

                // Marker vertical guide hairlines
                uiState.project.markers.forEach { mk ->
                    val mx = mk.frame * pxPerFrame + leadPadPx
                    drawLine(
                        StudioColors.AccentCyan.copy(alpha = 0.22f),
                        Offset(mx, 0f),
                        Offset(mx, size.height),
                        1.dp.toPx()
                    )
                }

                for (i in 0 until keyframes.lastIndex) {
                    val k0 = keyframes[i]
                    val k1 = keyframes[i + 1]
                    val x0 = k0.frame * pxPerFrame + leadPadPx
                    val x1 = k1.frame * pxPerFrame + leadPadPx
                    val isSelectedSpan = uiState.selectedBezierSpan?.let {
                        it.layerId == layer.id && it.property == property && it.startKeyframeId == k0.id
                    } ?: false

                    drawLine(
                        color = if (isSelectedSpan) StudioColors.AccentCyan else StudioColors.AccentAmber.copy(alpha = 0.4f),
                        start = Offset(x0, midY),
                        end = Offset(x1, midY),
                        strokeWidth = if (isSelectedSpan) 3.dp.toPx() else 1.8.dp.toPx()
                    )
                }

                val r = 5.dp.toPx()
                for (kf in keyframes) {
                    val cx = kf.frame * pxPerFrame + leadPadPx
                    val isSelectedKf = uiState.selectedKeyframe?.keyframeId == kf.id
                    val diamondPath = Path().apply {
                        moveTo(cx, midY - r)
                        lineTo(cx + r, midY)
                        lineTo(cx, midY + r)
                        lineTo(cx - r, midY)
                        close()
                    }
                    drawPath(
                        path = diamondPath,
                        color = if (isSelectedKf) StudioColors.AccentCyan else StudioColors.AccentAmber
                    )
                    drawPath(
                        path = diamondPath,
                        color = StudioColors.BgDeep,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                val playX = uiState.currentFrame * pxPerFrame + leadPadPx
                drawLine(StudioColors.PlayheadRed, Offset(playX, 0f), Offset(playX, size.height), 1.2.dp.toPx())
            }
        }
    }
}

@Composable
private fun TimeRulerCanvas(
    durationFrames: Int,
    fps: Int,
    currentFrame: Int,
    markers: List<TimelineMarker>,
    selectedMarkerId: String?,
    pxPerFrame: Float,
    onScrubFrame: (Int) -> Unit,
    onPinchZoomFactor: (Float) -> Unit,
    onSelectMarker: (String) -> Unit,
    onDragMarkerStart: () -> Unit,
    onDragMarkerFrame: (String, Int) -> Unit,
    onDragMarkerEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val leadPadPx = with(density) { 8.dp.toPx() }
    val markerHitRadiusPx = with(density) { 28.dp.toPx() }
    val latestPpf by rememberUpdatedState(pxPerFrame)
    val latestDuration by rememberUpdatedState(durationFrames)
    val latestMarkers by rememberUpdatedState(markers)

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val ppf = latestPpf
                val downX = down.position.x

                // Check if user grabbed a manual timeline marker flag first
                val hitMarker = latestMarkers.minByOrNull { abs((it.frame * ppf + leadPadPx) - downX) }
                    ?.takeIf { abs((it.frame * ppf + leadPadPx) - downX) <= markerHitRadiusPx }

                var pinchActive = false
                var lastPinchSpanX = 0f

                if (hitMarker != null) {
                    onSelectMarker(hitMarker.id)
                    var started = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            pinchActive = true
                            val curSpan = abs(pressed[1].position.x - pressed[0].position.x).coerceAtLeast(12f)
                            if (lastPinchSpanX > 0f) {
                                val factor = (curSpan / lastPinchSpanX).coerceIn(0.85f, 1.18f)
                                if (abs(factor - 1f) > 0.005f) {
                                    onPinchZoomFactor(factor)
                                }
                            }
                            lastPinchSpanX = curSpan
                            pressed.forEach { it.consume() }
                            continue
                        }
                        if (pinchActive) continue

                        val change = pressed.first()
                        if (abs(change.position.x - downX) > 4f && !started) {
                            onDragMarkerStart()
                            started = true
                        }
                        if (started) {
                            change.consume()
                            val nextFrame = ((change.position.x - leadPadPx) / latestPpf).roundToInt()
                                .coerceIn(0, (latestDuration - 1).coerceAtLeast(0))
                            onDragMarkerFrame(hitMarker.id, nextFrame)
                        }
                    }
                    if (started) onDragMarkerEnd()
                } else {
                    val initialFrame = ((downX - leadPadPx) / ppf).roundToInt()
                        .coerceIn(0, (latestDuration - 1).coerceAtLeast(0))
                    onScrubFrame(initialFrame)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        // Smooth 2-finger horizontal pinch-to-zoom on Timeline ruler
                        if (pressed.size >= 2) {
                            pinchActive = true
                            val curSpan = abs(pressed[1].position.x - pressed[0].position.x).coerceAtLeast(12f)
                            if (lastPinchSpanX > 0f) {
                                val factor = (curSpan / lastPinchSpanX).coerceIn(0.85f, 1.18f)
                                if (abs(factor - 1f) > 0.005f) {
                                    onPinchZoomFactor(factor)
                                }
                            }
                            lastPinchSpanX = curSpan
                            pressed.forEach { it.consume() }
                            continue
                        }
                        if (pinchActive) continue

                        val change = pressed.first()
                        change.consume()
                        val nextFrame = ((change.position.x - leadPadPx) / latestPpf).roundToInt()
                            .coerceIn(0, (latestDuration - 1).coerceAtLeast(0))
                        onScrubFrame(nextFrame)
                    }
                }
            }
        }
    ) {
        val majorStep = if (pxPerFrame < 12f) 15 else 10
        val minorStep = if (pxPerFrame < 12f) 5 else 2
        for (f in 0..durationFrames step minorStep) {
            val x = f * pxPerFrame + leadPadPx
            val isSec = f % fps == 0
            val isMajor = f % majorStep == 0
            val tickTop = when {
                isSec -> 6.dp.toPx()
                isMajor -> 12.dp.toPx()
                else -> 18.dp.toPx()
            }
            drawLine(
                color = if (isSec) StudioColors.TextSecondary else StudioColors.BorderStrong,
                start = Offset(x, tickTop),
                end = Offset(x, size.height),
                strokeWidth = if (isSec) 1.2.dp.toPx() else 0.8.dp.toPx()
            )
        }

        // Manual Timeline Marker Flags
        for (mk in markers) {
            val mx = mk.frame * pxPerFrame + leadPadPx
            val isSel = mk.id == selectedMarkerId
            val mkColor = if (isSel) StudioColors.AccentAmber else Color(
                OffscreenEffectsEngine.parseColorSafe(mk.colorHex, android.graphics.Color.parseColor("#22D3EE"))
            )
            val flagW = 5.5.dp.toPx()
            val flagPath = Path().apply {
                moveTo(mx - flagW, 2.dp.toPx())
                lineTo(mx + flagW, 2.dp.toPx())
                lineTo(mx + flagW, 11.dp.toPx())
                lineTo(mx, 17.dp.toPx())
                lineTo(mx - flagW, 11.dp.toPx())
                close()
            }
            drawPath(flagPath, color = mkColor)
            drawPath(flagPath, color = StudioColors.BgDeep, style = Stroke(1.dp.toPx()))
            drawLine(mkColor.copy(alpha = 0.8f), Offset(mx, 16.dp.toPx()), Offset(mx, size.height), 1.2.dp.toPx())
        }

        // Playhead Cap Triangle
        val playX = currentFrame * pxPerFrame + leadPadPx
        val capPath = Path().apply {
            moveTo(playX - 6.dp.toPx(), 2.dp.toPx())
            lineTo(playX + 6.dp.toPx(), 2.dp.toPx())
            lineTo(playX + 6.dp.toPx(), 10.dp.toPx())
            lineTo(playX, 19.dp.toPx())
            lineTo(playX - 6.dp.toPx(), 10.dp.toPx())
            close()
        }
        drawPath(capPath, color = StudioColors.PlayheadRed)
        drawLine(StudioColors.PlayheadRed, Offset(playX, 17.dp.toPx()), Offset(playX, size.height), 1.5.dp.toPx())
    }
}
