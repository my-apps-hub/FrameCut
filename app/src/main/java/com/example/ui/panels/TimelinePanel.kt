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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.OffscreenEffectsEngine
import com.example.model.AnimatableProperty
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.TimelineMarker
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.SegmentedPillBar
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.TimelineViewMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val TRACK_HEADER_WIDTH = 184.dp
private val TRACK_ROW_HEIGHT = 44.dp
private val RULER_HEIGHT = 38.dp

@Composable
fun TimelinePanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val comp = uiState.project.composition
    val audio = uiState.project.audioTrack
    val markers = uiState.project.markers
    val pxPerFrame = uiState.timelineZoomPxPerFrame
    val density = LocalDensity.current
    val timelineWidthDp = remember(comp.durationFrames, pxPerFrame, density) {
        with(density) { (comp.durationFrames * pxPerFrame + 160f).toDp() }.coerceAtLeast(620.dp)
    }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudio(context, uri)
        }
    }

    val formattedTimecode = remember(uiState.currentFrame, comp.fps) {
        val fps = comp.fps.coerceAtLeast(1)
        val totalSeconds = uiState.currentFrame / fps
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val frames = uiState.currentFrame % fps
        String.format(Locale.US, "%02d:%02d:%02d", minutes, seconds, frames)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .testTag("timeline_panel")
    ) {
        // 1. Clean Transport Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(StudioColors.SurfacePanel)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Transport Controls: Step Back | Play/Pause | Step Forward
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CompactIconToggle(
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = "Step back 1 frame",
                    selected = false,
                    onClick = { viewModel.stepFrame(-1) },
                    testTagName = "timeline_step_back"
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (uiState.isPlaying) StudioColors.AccentAmber else StudioColors.SurfaceControl)
                        .border(
                            1.dp,
                            if (uiState.isPlaying) StudioColors.AccentAmber else StudioColors.BorderStrong,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(role = Role.Button) { viewModel.togglePlayback() }
                        .testTag("timeline_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Pause playback" else "Start playback",
                        tint = if (uiState.isPlaying) StudioColors.BgDeep else StudioColors.AccentAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
                CompactIconToggle(
                    icon = Icons.Default.SkipNext,
                    contentDescription = "Step forward 1 frame",
                    selected = false,
                    onClick = { viewModel.stepFrame(1) },
                    testTagName = "timeline_step_forward"
                )
            }

            // Prominent Tabular Timecode Readout (00:01:12)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.BgDeep)
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formattedTimecode,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = StudioColors.AccentAmber,
                    maxLines = 1,
                    modifier = Modifier.testTag("timeline_timecode")
                )
                Text(
                    text = "F${uiState.currentFrame}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.TextMuted,
                    maxLines = 1
                )
            }

            // Clean Segmented Tracks | Speed Graph Toggle
            SegmentedPillBar(
                items = TimelineViewMode.entries,
                selectedItem = uiState.timelineViewMode,
                labelProvider = { it.label },
                iconProvider = { mode ->
                    if (mode == TimelineViewMode.TRACKS) Icons.Default.ViewStream else Icons.Default.Timeline
                },
                onSelect = { mode -> viewModel.setTimelineViewMode(mode) },
                testTagPrefix = "timeline_view"
            )

            // Add Marker (M)
            ToolPillButton(
                label = "Marker",
                icon = Icons.Default.BookmarkAdd,
                selected = false,
                onClick = { viewModel.addMarkerAtCurrentFrame() },
                testTagName = "timeline_add_marker"
            )

            // Audio Import / Mute Button
            if (audio.hasAudio) {
                CompactIconToggle(
                    icon = if (audio.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (audio.muted) "Unmute audio track" else "Mute audio track",
                    selected = !audio.muted,
                    accentColor = StudioColors.AccentAmber,
                    onClick = { viewModel.toggleAudioMute() },
                    testTagName = "timeline_audio_mute"
                )
            } else {
                ToolPillButton(
                    label = if (uiState.isDecodingAudio) "Decoding..." else "Audio",
                    icon = Icons.Default.GraphicEq,
                    selected = false,
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    testTagName = "timeline_import_audio"
                )
            }

            // Contextual Keyframe Clipboard Controls (appear cleanly only when a keyframe is selected)
            if (uiState.selectedKeyframe != null && uiState.timelineViewMode == TimelineViewMode.TRACKS) {
                CompactIconToggle(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Copy selected keyframe",
                    selected = false,
                    onClick = { viewModel.copySelectedKeyframe() },
                    testTagName = "kf_copy"
                )
                CompactIconToggle(
                    icon = Icons.Default.ContentPaste,
                    contentDescription = "Paste keyframe at playhead",
                    selected = uiState.clipboardKeyframe != null,
                    onClick = { viewModel.pasteKeyframeAtPlayhead() },
                    testTagName = "kf_paste"
                )
                CompactIconToggle(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Delete selected keyframe",
                    selected = false,
                    accentColor = StudioColors.DangerRed,
                    onClick = { viewModel.deleteSelectedKeyframe() },
                    testTagName = "kf_delete"
                )
            }

            // Selected Marker Quick Delete
            val selectedMarker = markers.firstOrNull { it.id == uiState.selectedMarkerId }
            if (selectedMarker != null && uiState.timelineViewMode == TimelineViewMode.TRACKS) {
                ToolPillButton(
                    label = "${selectedMarker.label} ×",
                    selected = true,
                    accentColor = StudioColors.DangerRed,
                    onClick = { viewModel.deleteMarker(selectedMarker.id) },
                    testTagName = "marker_delete_selected"
                )
            }

            // Zoom Controls (relevant in Tracks mode)
            if (uiState.timelineViewMode == TimelineViewMode.TRACKS) {
                CompactIconToggle(
                    icon = Icons.Default.ZoomOut,
                    contentDescription = "Zoom out timeline",
                    selected = false,
                    onClick = { viewModel.setTimelineZoom(pxPerFrame * 0.78f) }
                )
                CompactIconToggle(
                    icon = Icons.Default.ZoomIn,
                    contentDescription = "Zoom in timeline",
                    selected = false,
                    onClick = { viewModel.setTimelineZoom(pxPerFrame * 1.28f) }
                )
            }
        }

        HorizontalDivider(color = StudioColors.BorderSubtle)

        // 2. Full-Height Speed Graph OR Spacious Multi-Track Keyframe View
        if (uiState.timelineViewMode == TimelineViewMode.SPEED_GRAPH) {
            BezierGraphEditor(
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            return
        }

        // Ruler Row (Fixed Left Label + Horizontally Scrollable Ruler with Wide Grab Playhead Cap)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(RULER_HEIGHT)
                .background(StudioColors.BgDeep)
        ) {
            Box(
                modifier = Modifier
                    .width(TRACK_HEADER_WIDTH)
                    .fillMaxHeight()
                    .background(StudioColors.SurfacePanel)
                    .border(1.dp, StudioColors.BorderSubtle)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "LAYERS & TRACKS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    color = StudioColors.TextMuted,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
            ) {
                TimeRulerCanvas(
                    durationFrames = comp.durationFrames,
                    fps = comp.fps,
                    currentFrame = uiState.currentFrame,
                    markers = markers,
                    selectedMarkerId = uiState.selectedMarkerId,
                    pxPerFrame = pxPerFrame,
                    onScrubFrame = { viewModel.setCurrentFrame(it, snapToMarkers = true) },
                    onPinchZoomFactor = { factor -> viewModel.setTimelineZoom(pxPerFrame * factor) },
                    onSelectMarker = { viewModel.selectMarker(it) },
                    onDragMarkerStart = { viewModel.beginContinuousEdit() },
                    onDragMarkerFrame = { id, frame -> viewModel.moveMarkerFrame(id, frame, recordUndo = false) },
                    onDragMarkerEnd = { viewModel.endContinuousEdit() },
                    modifier = Modifier
                        .width(timelineWidthDp)
                        .fillMaxHeight()
                )
            }
        }

        HorizontalDivider(color = StudioColors.BorderSubtle)

        // Scrollable Multi-Track Body (44dp Spacious Rows + Crisp 1px Dividers)
        val displayLayers = remember(uiState.project.layers) { uiState.project.layers.asReversed() }
        val matteSourceIds = uiState.activeTrackMatteSourceIds

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(vScroll)
        ) {
            // Left Fixed Header Column (isolated from horizontal lane scroll)
            Column(
                modifier = Modifier
                    .width(TRACK_HEADER_WIDTH)
                    .background(StudioColors.SurfacePanel)
            ) {
                if (audio.hasAudio) {
                    AudioTrackHeaderRow(
                        displayName = audio.displayName,
                        muted = audio.muted,
                        onToggleMute = { viewModel.toggleAudioMute() },
                        onClear = { viewModel.clearAudioTrack() }
                    )
                    HorizontalDivider(color = StudioColors.BorderSubtle)
                }

                displayLayers.forEach { layer ->
                    val isExpanded = layer.id in uiState.expandedLayerIds
                    val isSelected = layer.id == uiState.selectedLayerId
                    val isMatteSource = layer.id in matteSourceIds

                    LayerTimelineHeaderRow(
                        layer = layer,
                        isSelected = isSelected,
                        isExpanded = isExpanded,
                        isMatteSource = isMatteSource,
                        onSelect = { viewModel.selectLayer(layer.id) },
                        onToggleExpand = { viewModel.toggleLayerExpanded(layer.id) }
                    )
                    HorizontalDivider(color = StudioColors.BorderSubtle)

                    if (isExpanded) {
                        visibleTrackPropertiesForLayer(layer).forEach { prop ->
                            val kfs = layer.tracks[prop].orEmpty()
                            val hasAtCurrent = kfs.any { it.frame == uiState.currentFrame }
                            PropertyTimelineHeaderRow(
                                property = prop,
                                hasKeyframeAtCurrent = hasAtCurrent,
                                isAnimated = kfs.isNotEmpty(),
                                onToggleKeyframe = { viewModel.toggleKeyframeAtCurrentFrame(layer.id, prop) }
                            )
                            HorizontalDivider(color = StudioColors.BorderSubtle.copy(alpha = 0.6f))
                        }
                    }
                }
            }

            // Right Horizontally Scrollable Keyframe Lanes
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
                    .background(StudioColors.BgDeep)
            ) {
                Column(modifier = Modifier.width(timelineWidthDp)) {
                    if (audio.hasAudio) {
                        AudioWaveformLane(
                            peaks = audio.peaks,
                            audioDurationMs = audio.durationMs,
                            compDurationFrames = comp.durationFrames,
                            fps = comp.fps,
                            currentFrame = uiState.currentFrame,
                            markers = markers,
                            pxPerFrame = pxPerFrame,
                            muted = audio.muted,
                            onScrubFrame = { viewModel.setCurrentFrame(it, snapToMarkers = true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(TRACK_ROW_HEIGHT)
                        )
                        HorizontalDivider(color = StudioColors.BorderSubtle)
                    }

                    displayLayers.forEach { layer ->
                        val isExpanded = layer.id in uiState.expandedLayerIds
                        val isSelected = layer.id == uiState.selectedLayerId

                        LayerSummaryTrackLane(
                            layer = layer,
                            isSelected = isSelected,
                            currentFrame = uiState.currentFrame,
                            markers = markers,
                            pxPerFrame = pxPerFrame,
                            onScrubFrame = { viewModel.setCurrentFrame(it, snapToMarkers = true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(TRACK_ROW_HEIGHT)
                        )
                        HorizontalDivider(color = StudioColors.BorderSubtle)

                        if (isExpanded) {
                            visibleTrackPropertiesForLayer(layer).forEach { prop ->
                                PropertyKeyframeLane(
                                    layer = layer,
                                    property = prop,
                                    uiState = uiState,
                                    pxPerFrame = pxPerFrame,
                                    viewModel = viewModel,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(TRACK_ROW_HEIGHT)
                                )
                                HorizontalDivider(color = StudioColors.BorderSubtle.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun visibleTrackPropertiesForLayer(layer: MotionLayer): List<AnimatableProperty> = buildList {
    add(AnimatableProperty.POSITION_X)
    add(AnimatableProperty.POSITION_Y)
    add(AnimatableProperty.SCALE_X)
    add(AnimatableProperty.SCALE_Y)
    add(AnimatableProperty.ROTATION)
    add(AnimatableProperty.OPACITY)
    if (layer.type == LayerType.TEXT) add(AnimatableProperty.TRACKING)
    if (layer.mask.mode == MaskMode.BOX_WIPE) {
        add(AnimatableProperty.MASK_X)
        add(AnimatableProperty.MASK_Y)
        add(AnimatableProperty.MASK_WIDTH)
        add(AnimatableProperty.MASK_HEIGHT)
        add(AnimatableProperty.MASK_ROTATION)
        add(AnimatableProperty.MASK_FEATHER)
    }
    if (layer.glowEffect.enabled) {
        add(AnimatableProperty.GLOW_INTENSITY)
        add(AnimatableProperty.GLOW_RADIUS)
    }
    if (layer.type == LayerType.SHAPE && layer.trimPath.enabled) {
        add(AnimatableProperty.TRIM_START)
        add(AnimatableProperty.TRIM_END)
        add(AnimatableProperty.TRIM_OFFSET)
    }
    if (layer.shakeEffect.enabled) {
        add(AnimatableProperty.SHAKE_AMPLITUDE)
        add(AnimatableProperty.SHAKE_ROTATION)
    }
    if (layer.sliceEffect.enabled) {
        add(AnimatableProperty.SLICE_SPLIT_DISTANCE)
        add(AnimatableProperty.SLICE_SLIDE_OFFSET)
    }
    if (layer.shatterEffect.enabled) {
        add(AnimatableProperty.SHATTER_PROGRESS)
    }
}

@Composable
private fun AudioTrackHeaderRow(
    displayName: String,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TRACK_ROW_HEIGHT)
            .background(StudioColors.SurfaceElevated.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = if (muted) StudioColors.TextMuted else StudioColors.AccentCyan,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = displayName.ifBlank { "Audio" },
                style = MaterialTheme.typography.bodySmall,
                color = if (muted) StudioColors.TextMuted else StudioColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onToggleMute),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Mute audio",
                    tint = if (muted) StudioColors.DangerRed else StudioColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onClear),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove audio track",
                    tint = StudioColors.TextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun LayerTimelineHeaderRow(
    layer: MotionLayer,
    isSelected: Boolean,
    isExpanded: Boolean,
    isMatteSource: Boolean,
    onSelect: () -> Unit,
    onToggleExpand: () -> Unit
) {
    val dotColor = when (layer.type) {
        LayerType.TEXT -> StudioColors.LayerTextDot
        LayerType.SHAPE -> StudioColors.LayerShapeDot
        LayerType.NULL -> StudioColors.LayerNullDot
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TRACK_ROW_HEIGHT)
            .background(if (isSelected) StudioColors.SurfaceElevated else StudioColors.SurfacePanel)
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onToggleExpand),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (isExpanded) "Collapse ${layer.name} tracks" else "Expand ${layer.name} tracks",
                tint = StudioColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = layer.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) StudioColors.TextPrimary else StudioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isMatteSource) {
            Text(
                text = "MATTE",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = StudioColors.AccentCyan
            )
        }
    }
}

@Composable
private fun PropertyTimelineHeaderRow(
    property: AnimatableProperty,
    hasKeyframeAtCurrent: Boolean,
    isAnimated: Boolean,
    onToggleKeyframe: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TRACK_ROW_HEIGHT)
            .background(StudioColors.BgDeep.copy(alpha = 0.55f))
            .padding(start = 28.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = property.label,
            style = MaterialTheme.typography.bodySmall,
            color = if (isAnimated) StudioColors.TextPrimary else StudioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        // Dedicated 42dp touch-target Keyframe Diamond Toggle on right
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onToggleKeyframe)
                .semantics {
                    contentDescription = if (hasKeyframeAtCurrent) "Remove ${property.label} keyframe" else "Add ${property.label} keyframe"
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(12.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.45f
                val path = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                if (hasKeyframeAtCurrent) {
                    drawPath(path, color = StudioColors.AccentAmber)
                } else {
                    drawPath(
                        path,
                        color = if (isAnimated) StudioColors.AccentAmber.copy(alpha = 0.7f) else StudioColors.TextMuted,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioWaveformLane(
    peaks: List<Float>,
    audioDurationMs: Long,
    compDurationFrames: Int,
    fps: Int,
    currentFrame: Int,
    markers: List<TimelineMarker>,
    pxPerFrame: Float,
    muted: Boolean,
    onScrubFrame: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val leadPadPx = with(density) { 10.dp.toPx() }
    val latestPpf by rememberUpdatedState(pxPerFrame)
    val latestDur by rememberUpdatedState(compDurationFrames)

    Canvas(
        modifier = modifier
            .background(StudioColors.SurfaceElevated.copy(alpha = 0.28f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val frame = ((down.position.x - leadPadPx) / latestPpf).roundToInt()
                        .coerceIn(0, (latestDur - 1).coerceAtLeast(0))
                    onScrubFrame(frame)
                }
            }
    ) {
        val midY = size.height * 0.5f
        val maxHalfH = size.height * 0.36f
        val compDurationMs = (compDurationFrames.toFloat() / fps.coerceAtLeast(1)) * 1000f
        val audioTotalPx = if (audioDurationMs > 0L && compDurationMs > 0f) {
            (audioDurationMs / compDurationMs) * (compDurationFrames * pxPerFrame)
        } else {
            compDurationFrames * pxPerFrame
        }
        val waveColor = if (muted) StudioColors.TextMuted.copy(alpha = 0.35f) else StudioColors.AccentCyan.copy(alpha = 0.72f)
        if (peaks.isNotEmpty() && audioTotalPx > 1f) {
            val stepPx = audioTotalPx / peaks.size
            peaks.forEachIndexed { idx, amp ->
                val x = leadPadPx + idx * stepPx
                if (x > size.width) return@forEachIndexed
                val h = (amp.coerceIn(0.05f, 1f) * maxHalfH)
                drawLine(waveColor, Offset(x, midY - h), Offset(x, midY + h), strokeWidth = max(1.2f, stepPx * 0.65f))
            }
        }

        for (mk in markers) {
            val mx = mk.frame * pxPerFrame + leadPadPx
            drawLine(StudioColors.AccentCyan.copy(alpha = 0.35f), Offset(mx, 0f), Offset(mx, size.height), 1.dp.toPx())
        }

        val playX = currentFrame * pxPerFrame + leadPadPx
        drawLine(StudioColors.PlayheadRed, Offset(playX, 0f), Offset(playX, size.height), 1.4.dp.toPx())
    }
}

@Composable
private fun LayerSummaryTrackLane(
    layer: MotionLayer,
    isSelected: Boolean,
    currentFrame: Int,
    markers: List<TimelineMarker>,
    pxPerFrame: Float,
    onScrubFrame: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val leadPadPx = with(density) { 10.dp.toPx() }
    val latestPpf by rememberUpdatedState(pxPerFrame)

    val allFrames = remember(layer.tracks) {
        layer.tracks.values.flatten().map { it.frame }.distinct().sorted()
    }

    Canvas(
        modifier = modifier
            .background(if (isSelected) StudioColors.SurfaceElevated.copy(alpha = 0.45f) else Color.Transparent)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val frame = ((down.position.x - leadPadPx) / latestPpf).roundToInt().coerceAtLeast(0)
                    onScrubFrame(frame)
                }
            }
    ) {
        val midY = size.height * 0.5f

        // Subtle duration bar connecting first to last keyframe
        if (allFrames.size >= 2) {
            val startX = allFrames.first() * pxPerFrame + leadPadPx
            val endX = allFrames.last() * pxPerFrame + leadPadPx
            drawRoundRect(
                color = if (isSelected) StudioColors.AccentAmber.copy(alpha = 0.16f) else StudioColors.SurfaceControl.copy(alpha = 0.6f),
                topLeft = Offset(startX, midY - 7.dp.toPx()),
                size = Size((endX - startX).coerceAtLeast(6f), 14.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }

        // Marker guide hairlines
        for (mk in markers) {
            val mx = mk.frame * pxPerFrame + leadPadPx
            drawLine(StudioColors.AccentCyan.copy(alpha = 0.25f), Offset(mx, 0f), Offset(mx, size.height), 1.dp.toPx())
        }

        // Summary keyframe dots
        val r = 4.5.dp.toPx()
        for (f in allFrames) {
            val kx = f * pxPerFrame + leadPadPx
            val diamond = Path().apply {
                moveTo(kx, midY - r)
                lineTo(kx + r, midY)
                lineTo(kx, midY + r)
                lineTo(kx - r, midY)
                close()
            }
            drawPath(diamond, color = StudioColors.AccentAmber.copy(alpha = 0.85f))
        }

        val playX = currentFrame * pxPerFrame + leadPadPx
        drawLine(StudioColors.PlayheadRed, Offset(playX, 0f), Offset(playX, size.height), 1.4.dp.toPx())
    }
}

@Composable
private fun PropertyKeyframeLane(
    layer: MotionLayer,
    property: AnimatableProperty,
    uiState: StudioUiState,
    pxPerFrame: Float,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val keyframes = layer.tracks[property].orEmpty()
    val markers = uiState.project.markers
    val density = LocalDensity.current
    val leadPadPx = with(density) { 10.dp.toPx() }
    val hitRadiusPx = with(density) { 26.dp.toPx() }

    val latestKfs by rememberUpdatedState(keyframes)
    val latestPpf by rememberUpdatedState(pxPerFrame)
    val latestDur by rememberUpdatedState(uiState.project.composition.durationFrames)

    Canvas(
        modifier = modifier.pointerInput(layer.id, property) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val ppf = latestPpf
                val kfs = latestKfs
                val downX = down.position.x

                // 1. Hit-test Keyframe Diamond (26dp radius)
                val hitKf = kfs.minByOrNull { abs((it.frame * ppf + leadPadPx) - downX) }
                    ?.takeIf { abs((it.frame * ppf + leadPadPx) - downX) <= hitRadiusPx }

                if (hitKf != null) {
                    viewModel.selectKeyframe(layer.id, property, hitKf.id)
                    var dragged = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.pressed } ?: break
                        val dx = abs(change.position.x - downX)
                        if (dx > 5f && !dragged) {
                            viewModel.beginContinuousEdit()
                            dragged = true
                        }
                        if (dragged) {
                            change.consume()
                            val nextFrame = ((change.position.x - leadPadPx) / latestPpf).roundToInt()
                                .coerceIn(0, (latestDur - 1).coerceAtLeast(0))
                            viewModel.moveKeyframeFrame(layer.id, property, hitKf.id, nextFrame, recordUndo = false)
                        }
                    }
                    if (dragged) {
                        viewModel.endContinuousEdit()
                    }
                } else {
                    // 2. Check if user tapped between 2 keyframes to open its Bezier Curve in Speed Graph
                    var matchedSpan: Pair<String, String>? = null
                    for (i in 0 until kfs.lastIndex) {
                        val x0 = kfs[i].frame * ppf + leadPadPx
                        val x1 = kfs[i + 1].frame * ppf + leadPadPx
                        if (downX in (x0 + 8f)..(x1 - 8f)) {
                            matchedSpan = kfs[i].id to kfs[i + 1].id
                            break
                        }
                    }
                    if (matchedSpan != null) {
                        viewModel.selectBezierSpan(layer.id, property, matchedSpan.first, matchedSpan.second, openGraph = true)
                    } else {
                        val frame = ((downX - leadPadPx) / ppf).roundToInt()
                            .coerceIn(0, (latestDur - 1).coerceAtLeast(0))
                        viewModel.setCurrentFrame(frame, snapToMarkers = true)
                    }
                }
            }
        }
    ) {
        val midY = size.height * 0.5f

        // Marker hairlines
        for (mk in markers) {
            val mx = mk.frame * pxPerFrame + leadPadPx
            drawLine(StudioColors.AccentCyan.copy(alpha = 0.22f), Offset(mx, 0f), Offset(mx, size.height), 1.dp.toPx())
        }

        // Easing span connectors between consecutive keyframes
        for (i in 0 until keyframes.lastIndex) {
            val k0 = keyframes[i]
            val k1 = keyframes[i + 1]
            val x0 = k0.frame * pxPerFrame + leadPadPx
            val x1 = k1.frame * pxPerFrame + leadPadPx
            val isSpanSel = uiState.selectedBezierSpan?.let {
                it.layerId == layer.id && it.property == property && it.startKeyframeId == k0.id
            } == true
            drawLine(
                color = if (isSpanSel) StudioColors.AccentAmber else StudioColors.BorderStrong,
                start = Offset(x0, midY),
                end = Offset(x1, midY),
                strokeWidth = if (isSpanSel) 2.5.dp.toPx() else 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Crisp Keyframe Diamonds
        val r = 6.dp.toPx()
        for (kf in keyframes) {
            val kx = kf.frame * pxPerFrame + leadPadPx
            val isSel = uiState.selectedKeyframe?.let {
                it.layerId == layer.id && it.property == property && it.keyframeId == kf.id
            } == true
            val diamond = Path().apply {
                moveTo(kx, midY - r)
                lineTo(kx + r, midY)
                lineTo(kx, midY + r)
                lineTo(kx - r, midY)
                close()
            }
            drawPath(diamond, color = if (isSel) StudioColors.TextPrimary else StudioColors.AccentAmber)
            drawPath(
                diamond,
                color = if (isSel) StudioColors.AccentAmber else StudioColors.BgDeep,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        val playX = uiState.currentFrame * pxPerFrame + leadPadPx
        drawLine(StudioColors.PlayheadRed, Offset(playX, 0f), Offset(playX, size.height), 1.4.dp.toPx())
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
    val leadPadPx = with(density) { 10.dp.toPx() }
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
                isSec -> 12.dp.toPx()
                isMajor -> 19.dp.toPx()
                else -> 26.dp.toPx()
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
                OffscreenEffectsEngine.parseColorSafe(mk.colorHex, android.graphics.Color.parseColor("#38BDF8"))
            )
            val flagW = 6.dp.toPx()
            val flagPath = Path().apply {
                moveTo(mx - flagW, 4.dp.toPx())
                lineTo(mx + flagW, 4.dp.toPx())
                lineTo(mx + flagW, 14.dp.toPx())
                lineTo(mx, 21.dp.toPx())
                lineTo(mx - flagW, 14.dp.toPx())
                close()
            }
            drawPath(flagPath, color = mkColor)
            drawPath(flagPath, color = StudioColors.BgDeep, style = Stroke(1.dp.toPx()))
            drawLine(mkColor.copy(alpha = 0.8f), Offset(mx, 20.dp.toPx()), Offset(mx, size.height), 1.2.dp.toPx())
        }

        // Wide, Easy-to-Grab Playhead Cap Pill + Pointer Tip
        val playX = currentFrame * pxPerFrame + leadPadPx
        val capHalfW = 10.dp.toPx()
        val capTop = 3.dp.toPx()
        val capH = 17.dp.toPx()
        drawRoundRect(
            color = StudioColors.PlayheadRed,
            topLeft = Offset(playX - capHalfW, capTop),
            size = Size(capHalfW * 2f, capH),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
        )
        // Subtle tactile grip notch inside the wide cap
        drawLine(
            color = StudioColors.BgDeep.copy(alpha = 0.7f),
            start = Offset(playX - 3.dp.toPx(), capTop + 5.dp.toPx()),
            end = Offset(playX - 3.dp.toPx(), capTop + capH - 5.dp.toPx()),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = StudioColors.BgDeep.copy(alpha = 0.7f),
            start = Offset(playX + 3.dp.toPx(), capTop + 5.dp.toPx()),
            end = Offset(playX + 3.dp.toPx(), capTop + capH - 5.dp.toPx()),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round
        )
        val tipPath = Path().apply {
            moveTo(playX - 5.dp.toPx(), capTop + capH - 1.dp.toPx())
            lineTo(playX + 5.dp.toPx(), capTop + capH - 1.dp.toPx())
            lineTo(playX, capTop + capH + 7.dp.toPx())
            close()
        }
        drawPath(tipPath, color = StudioColors.PlayheadRed)
        drawLine(StudioColors.PlayheadRed, Offset(playX, capTop + capH + 5.dp.toPx()), Offset(playX, size.height), 1.6.dp.toPx())
    }
}
