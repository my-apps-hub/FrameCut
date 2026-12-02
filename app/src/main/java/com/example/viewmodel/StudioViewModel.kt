package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.assistant.AssistantMode
import com.example.assistant.GeminiMotionClient
import com.example.assistant.MotionAssistantContextBuilder
import com.example.assistant.MotionDraftValidator
import com.example.assistant.SecureApiKeyStore
import com.example.engine.AfterEffectsJsxExporter
import com.example.engine.ArabicTextEngine
import com.example.engine.AudioPlaybackController
import com.example.engine.AudioWaveformDecoder
import com.example.engine.ExportFileHelper
import com.example.engine.ExportProgress
import com.example.engine.ExportRenderer
import com.example.engine.ExportTab
import com.example.engine.Mp4ExportConfig
import com.example.engine.Mp4PreviewExporter
import com.example.engine.OffscreenEffectsEngine
import com.example.engine.PngExportConfig
import com.example.engine.SnapGuideLine
import com.example.engine.SpatialPathEngine
import com.example.engine.StarterSceneFactory
import com.example.engine.TransformEngine
import com.example.model.AnimatableProperty
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackConfig
import com.example.model.CubicBezierEasing
import com.example.model.CustomFontRepository
import com.example.model.EchoEffectConfig
import com.example.model.GlowEffectConfig
import com.example.model.ImportedFont
import com.example.model.Keyframe
import com.example.model.LayerBlendMode
import com.example.model.LayerType
import com.example.model.MaskConfig
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.ProjectRepository
import com.example.model.ProjectSerializer
import com.example.model.SavedProjectMeta
import com.example.model.ShakeEffectConfig
import com.example.model.ShapeKind
import com.example.model.ShatterEffectConfig
import com.example.model.SliceEffectConfig
import com.example.model.StrokeLineCap
import com.example.model.StudioFont
import com.example.model.StudioProject
import com.example.model.TextAlignMode
import com.example.model.TextDirectionMode
import com.example.model.TimelineMarker
import com.example.model.TrimPathConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

class StudioViewModel : ViewModel() {

    companion object {
        const val MAX_UNDO_STEPS = 50
        private const val AUTO_SAVE_DEBOUNCE_MS = 2_000L
    }

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val audioPlayer = AudioPlaybackController()
    private val undoStack = ArrayDeque<StudioProject>()
    private val redoStack = ArrayDeque<StudioProject>()
    private var appContextRef: Context? = null
    private var workspaceInitialized = false
    private var playbackJob: Job? = null
    private var exportJob: Job? = null
    private var assistantJob: Job? = null
    private var autoSaveJob: Job? = null
    private var statusClearJob: Job? = null
    private var dragSnapshotTaken = false
    private var preSoloVisibility: Map<String, Boolean> = emptyMap()

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        exportJob?.cancel()
        assistantJob?.cancel()
        autoSaveJob?.cancel()
        audioPlayer.release()
    }

    private fun pushUndoSnapshot(project: StudioProject) {
        while (undoStack.size >= MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(project)
        redoStack.clear()
    }

    fun beginContinuousEdit() {
        if (!dragSnapshotTaken) {
            pushUndoSnapshot(_uiState.value.project)
            dragSnapshotTaken = true
            syncUndoFlags()
        }
    }

    fun endContinuousEdit() {
        dragSnapshotTaken = false
        _uiState.update { it.copy(activeSnapGuides = emptyList()) }
        scheduleDebouncedAutoSave()
    }

    private fun syncUndoFlags() {
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoDepth = undoStack.size,
                redoDepth = redoStack.size
            )
        }
    }

    private fun mutateProject(recordUndo: Boolean = true, transform: (StudioProject) -> StudioProject) {
        var didChange = false
        _uiState.update { state ->
            val updated = transform(state.project)
            if (updated == state.project) return@update state
            didChange = true
            if (recordUndo) {
                pushUndoSnapshot(state.project)
            }
            state.copy(
                project = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoDepth = undoStack.size,
                redoDepth = redoStack.size
            )
        }
        if (didChange) {
            scheduleDebouncedAutoSave()
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        while (redoStack.size >= MAX_UNDO_STEPS) {
            redoStack.removeFirst()
        }
        redoStack.addLast(_uiState.value.project)
        _uiState.update {
            it.copy(
                project = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoDepth = undoStack.size,
                redoDepth = redoStack.size
            )
        }
        scheduleDebouncedAutoSave()
        postStatus("Undo (${undoStack.size}/$MAX_UNDO_STEPS)")
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        while (undoStack.size >= MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(_uiState.value.project)
        _uiState.update {
            it.copy(
                project = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                undoDepth = undoStack.size,
                redoDepth = redoStack.size
            )
        }
        scheduleDebouncedAutoSave()
        postStatus("Redo")
    }

    fun postStatus(message: String) {
        statusClearJob?.cancel()
        _uiState.update { it.copy(statusMessage = message) }
        statusClearJob = viewModelScope.launch {
            delay(2400)
            _uiState.update { it.copy(statusMessage = null) }
        }
    }

    // --- Playback & Timeline Controls (Synchronized with Audio) ---

    fun togglePlayback() {
        if (_uiState.value.isPlaying) pause() else play()
    }

    fun play() {
        if (_uiState.value.isPlaying) return
        val startFrame = _uiState.value.currentFrame
        val startFps = _uiState.value.project.composition.fps
        _uiState.update { it.copy(isPlaying = true) }
        audioPlayer.startFromFrame(startFrame, startFps)

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastTickNs = System.nanoTime()
            var fractionalFrame = startFrame.toFloat()
            while (isActive && _uiState.value.isPlaying) {
                val comp = _uiState.value.project.composition
                val fps = comp.fps.coerceAtLeast(1)
                val duration = comp.durationFrames.coerceAtLeast(2)
                delay((1000L / fps).coerceAtLeast(10L))
                val nowNs = System.nanoTime()
                val elapsedSec = ((nowNs - lastTickNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.2f)
                lastTickNs = nowNs
                val prevFrameInt = fractionalFrame.toInt()
                fractionalFrame += elapsedSec * fps
                var looped = false
                if (fractionalFrame >= duration) {
                    fractionalFrame %= duration
                    looped = true
                }
                val nextFrame = fractionalFrame.toInt().coerceIn(0, duration - 1)
                if (nextFrame != prevFrameInt || looped) {
                    _uiState.update { it.copy(currentFrame = nextFrame) }
                    audioPlayer.syncDuringPlayback(nextFrame, fps, loopedToStart = looped)
                }
            }
        }
    }

    fun pause() {
        playbackJob?.cancel()
        playbackJob = null
        audioPlayer.pause()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun setCurrentFrame(frame: Int, snapToMarkers: Boolean = false) {
        val maxFrame = (_uiState.value.project.composition.durationFrames - 1).coerceAtLeast(0)
        val clamped = frame.coerceIn(0, maxFrame)
        val finalFrame = if (snapToMarkers) snapFrameToMarkersIfEnabled(clamped) else clamped
        _uiState.update { it.copy(currentFrame = finalFrame) }
        audioPlayer.seekToFrame(finalFrame, _uiState.value.project.composition.fps)
    }

    fun stepFrame(delta: Int) {
        pause()
        val maxFrame = (_uiState.value.project.composition.durationFrames - 1).coerceAtLeast(0)
        val next = (_uiState.value.currentFrame + delta).coerceIn(0, maxFrame)
        _uiState.update { it.copy(currentFrame = next) }
        audioPlayer.seekToFrame(next, _uiState.value.project.composition.fps)
    }

    fun setFps(fps: Int) {
        val cleanFps = if (fps == 60) 60 else 30
        mutateProject { p -> p.copy(composition = p.composition.copy(fps = cleanFps)) }
        audioPlayer.seekToFrame(_uiState.value.currentFrame, cleanFps)
        postStatus("Frame rate: ${cleanFps}fps")
    }

    fun setDurationFrames(frames: Int) {
        val clamped = frames.coerceIn(30, 1800)
        mutateProject { p -> p.copy(composition = p.composition.copy(durationFrames = clamped)) }
        _uiState.update { it.copy(currentFrame = it.currentFrame.coerceAtMost(clamped - 1)) }
    }

    fun setTimelineZoom(pxPerFrame: Float) {
        _uiState.update { it.copy(timelineZoomPxPerFrame = pxPerFrame.coerceIn(3f, 28f)) }
    }

    // --- Audio Track & Waveform ---

    fun importAudio(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        pause()
        _uiState.update { it.copy(isDecodingAudio = true) }
        postStatus("Decoding audio waveform...")

        viewModelScope.launch {
            val result = AudioWaveformDecoder.decodeWaveform(context.applicationContext, uri)
            result.onSuccess { decoded ->
                val curAudio = _uiState.value.project.audioTrack
                val newConfig = AudioTrackConfig(
                    uriString = uri.toString(),
                    displayName = decoded.displayName,
                    durationMs = decoded.durationMs,
                    volume = curAudio.volume,
                    muted = curAudio.muted,
                    peaks = decoded.peaks
                )
                mutateProject { p -> p.copy(audioTrack = newConfig) }
                audioPlayer.load(context.applicationContext, newConfig.uriString, newConfig.volume, newConfig.muted)
                audioPlayer.seekToFrame(_uiState.value.currentFrame, _uiState.value.project.composition.fps)
                _uiState.update { it.copy(isDecodingAudio = false) }
                postStatus("Audio loaded: ${decoded.displayName}")
            }.onFailure { err ->
                _uiState.update { it.copy(isDecodingAudio = false) }
                postStatus("Audio decode failed: ${err.message ?: "unsupported format"}")
            }
        }
    }

    fun setAudioVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        mutateProject(recordUndo = false) { p ->
            p.copy(audioTrack = p.audioTrack.copy(volume = clamped, muted = false))
        }
        audioPlayer.setVolume(clamped, muted = false)
    }

    fun toggleAudioMute() {
        val nextMuted = !_uiState.value.project.audioTrack.muted
        mutateProject(recordUndo = false) { p ->
            p.copy(audioTrack = p.audioTrack.copy(muted = nextMuted))
        }
        audioPlayer.setVolume(_uiState.value.project.audioTrack.volume, nextMuted)
    }

    fun clearAudioTrack() {
        pause()
        audioPlayer.release()
        mutateProject { p -> p.copy(audioTrack = AudioTrackConfig()) }
        postStatus("Audio track removed")
    }

    // --- Manual Timeline Markers & Marker Snapping ---

    fun snapFrameToMarkersIfEnabled(rawFrame: Int, radiusFrames: Int = 2): Int {
        val state = _uiState.value
        if (!state.snappingEnabled || state.project.markers.isEmpty()) return rawFrame
        val nearest = state.project.markers.minByOrNull { abs(it.frame - rawFrame) } ?: return rawFrame
        return if (abs(nearest.frame - rawFrame) <= radiusFrames) nearest.frame else rawFrame
    }

    fun addMarkerAtCurrentFrame(label: String = "") {
        val frame = _uiState.value.currentFrame
        val existing = _uiState.value.project.markers.firstOrNull { it.frame == frame }
        if (existing != null) {
            _uiState.update { it.copy(selectedMarkerId = existing.id) }
            postStatus("Marker selected @ F$frame")
            return
        }
        val count = _uiState.value.project.markers.size + 1
        val newMarker = TimelineMarker(
            id = "mk_${UUID.randomUUID().toString().take(6)}",
            frame = frame,
            label = label.ifBlank { "Beat $count" },
            colorHex = "#22D3EE"
        )
        mutateProject { p ->
            p.copy(markers = (p.markers + newMarker).sortedBy { it.frame })
        }
        _uiState.update { it.copy(selectedMarkerId = newMarker.id) }
        postStatus("Added marker '${newMarker.label}' @ F$frame")
    }

    fun selectMarker(markerId: String?) {
        _uiState.update { it.copy(selectedMarkerId = markerId) }
    }

    fun moveMarkerFrame(markerId: String, newFrame: Int, recordUndo: Boolean = false) {
        val maxFrame = (_uiState.value.project.composition.durationFrames - 1).coerceAtLeast(0)
        val clamped = newFrame.coerceIn(0, maxFrame)
        mutateProject(recordUndo = recordUndo) { p ->
            val updated = p.markers.map { m ->
                if (m.id == markerId) m.copy(frame = clamped) else m
            }.sortedBy { it.frame }
            p.copy(markers = updated)
        }
    }

    fun renameMarker(markerId: String, newLabel: String) {
        mutateProject { p ->
            p.copy(markers = p.markers.map { if (it.id == markerId) it.copy(label = newLabel.take(28)) else it })
        }
    }

    fun deleteMarker(markerId: String) {
        mutateProject { p ->
            p.copy(markers = p.markers.filterNot { it.id == markerId })
        }
        _uiState.update { if (it.selectedMarkerId == markerId) it.copy(selectedMarkerId = null) else it }
        postStatus("Marker deleted")
    }

    // --- Stage & Workspace Controls ---

    fun setAspectRatio(preset: AspectRatioPreset) {
        val oldComp = _uiState.value.project.composition
        val dx = (preset.compWidth - oldComp.width) * 0.5f
        val dy = (preset.compHeight - oldComp.height) * 0.5f
        mutateProject { p ->
            val shiftedLayers = p.layers.map { layer ->
                if (layer.parentId == null) {
                    val shiftedPosX = layer.tracks[AnimatableProperty.POSITION_X]?.map { it.copy(value = it.value + dx) }
                    val shiftedPosY = layer.tracks[AnimatableProperty.POSITION_Y]?.map { it.copy(value = it.value + dy) }
                    val shiftedMaskX = layer.tracks[AnimatableProperty.MASK_X]?.map { it.copy(value = it.value + dx) }
                    val shiftedMaskY = layer.tracks[AnimatableProperty.MASK_Y]?.map { it.copy(value = it.value + dy) }
                    val newTracks = layer.tracks.toMutableMap().apply {
                        if (shiftedPosX != null) put(AnimatableProperty.POSITION_X, shiftedPosX)
                        if (shiftedPosY != null) put(AnimatableProperty.POSITION_Y, shiftedPosY)
                        if (shiftedMaskX != null) put(AnimatableProperty.MASK_X, shiftedMaskX)
                        if (shiftedMaskY != null) put(AnimatableProperty.MASK_Y, shiftedMaskY)
                    }
                    layer.copy(
                        x = layer.x + dx,
                        y = layer.y + dy,
                        mask = layer.mask.copy(x = layer.mask.x + dx, y = layer.mask.y + dy),
                        tracks = newTracks
                    )
                } else layer
            }
            p.copy(composition = p.composition.copy(aspectRatio = preset), layers = shiftedLayers)
        }
        resetStageView()
        postStatus("Canvas ${preset.label} (${preset.compWidth}×${preset.compHeight})")
    }

    fun setTool(tool: StageTool) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun togglePivotTool() {
        _uiState.update {
            it.copy(activeTool = if (it.activeTool == StageTool.PIVOT) StageTool.SELECT else StageTool.PIVOT)
        }
    }

    fun toggleMaskEditTool() {
        _uiState.update {
            it.copy(activeTool = if (it.activeTool == StageTool.MASK) StageTool.SELECT else StageTool.MASK)
        }
    }

    fun togglePathTool() {
        _uiState.update {
            it.copy(activeTool = if (it.activeTool == StageTool.PATH) StageTool.SELECT else StageTool.PATH)
        }
    }

    fun selectRailTab(context: Context, tab: ToolRailTab) {
        val current = _uiState.value.activeRailTab
        val next = if (current == tab) null else tab
        if (next == ToolRailTab.IDEAS) {
            refreshApiKeyStatus(context)
        }
        _uiState.update {
            it.copy(
                activeRailTab = next,
                isAssistantDrawerOpen = next == ToolRailTab.IDEAS
            )
        }
    }

    fun closeRailPanel() {
        _uiState.update { it.copy(activeRailTab = null, isAssistantDrawerOpen = false) }
    }

    fun setTimelineViewMode(mode: TimelineViewMode) {
        _uiState.update { state ->
            val span = if (mode == TimelineViewMode.SPEED_GRAPH) {
                resolveActiveBezierSpan(state)
            } else state.selectedBezierSpan
            state.copy(
                timelineViewMode = mode,
                isGraphDrawerOpen = mode == TimelineViewMode.SPEED_GRAPH,
                selectedBezierSpan = span
            )
        }
    }

    fun toggleLayerSolo(layerId: String) {
        val state = _uiState.value
        val layers = state.project.layers
        if (layers.none { it.id == layerId }) return
        if (state.soloLayerId == layerId) {
            val saved = preSoloVisibility
            preSoloVisibility = emptyMap()
            mutateProject(recordUndo = false) { p ->
                p.copy(layers = p.layers.map { l -> l.copy(visible = saved[l.id] ?: true) })
            }
            _uiState.update { it.copy(soloLayerId = null) }
            postStatus("Solo off")
        } else {
            if (state.soloLayerId == null) {
                preSoloVisibility = layers.associate { it.id to it.visible }
            }
            mutateProject(recordUndo = false) { p ->
                p.copy(layers = p.layers.map { l -> l.copy(visible = l.id == layerId) })
            }
            val targetName = layers.firstOrNull { it.id == layerId }?.name ?: "Layer"
            _uiState.update { it.copy(soloLayerId = layerId, selectedLayerId = layerId) }
            postStatus("Solo: $targetName")
        }
    }

    fun toggleUniformScaleLock() {
        _uiState.update { it.copy(uniformScaleLock = !it.uniformScaleLock) }
    }

    fun toggleSafeGuides() {
        _uiState.update { it.copy(showSafeGuides = !it.showSafeGuides) }
    }

    fun toggleCheckerboard() {
        _uiState.update { it.copy(showCheckerboard = !it.showCheckerboard) }
    }

    fun toggleSnapping() {
        _uiState.update { it.copy(snappingEnabled = !it.snappingEnabled, activeSnapGuides = emptyList()) }
    }

    fun setActiveSnapGuides(guides: List<SnapGuideLine>) {
        _uiState.update { it.copy(activeSnapGuides = guides) }
    }

    fun adjustStageZoom(multiplier: Float) {
        _uiState.update { it.copy(stageZoom = (it.stageZoom * multiplier).coerceIn(0.25f, 4f)) }
    }

    fun setStageZoomAndPan(zoom: Float, panX: Float, panY: Float) {
        _uiState.update {
            it.copy(
                stageZoom = zoom.coerceIn(0.25f, 4f),
                stagePanX = panX.coerceIn(-2400f, 2400f),
                stagePanY = panY.coerceIn(-2400f, 2400f)
            )
        }
    }

    fun panStageBy(dx: Float, dy: Float) {
        _uiState.update {
            it.copy(
                stagePanX = (it.stagePanX + dx).coerceIn(-2400f, 2400f),
                stagePanY = (it.stagePanY + dy).coerceIn(-2400f, 2400f)
            )
        }
    }

    fun resetStageView() {
        _uiState.update { it.copy(stageZoom = 1f, stagePanX = 0f, stagePanY = 0f) }
    }

    fun setInspectorTab(tab: InspectorTab) {
        _uiState.update { it.copy(inspectorTab = tab) }
    }

    fun setCompactDockTab(tab: CompactDockTab) {
        _uiState.update { state ->
            val span = if (tab == CompactDockTab.GRAPH) {
                resolveActiveBezierSpan(state)
            } else state.selectedBezierSpan
            state.copy(compactDockTab = tab, selectedBezierSpan = span)
        }
    }

    fun toggleGraphDrawer(forceOpen: Boolean? = null) {
        _uiState.update { state ->
            val nextOpen = forceOpen ?: !state.isGraphDrawerOpen
            val span = if (nextOpen) resolveActiveBezierSpan(state) else state.selectedBezierSpan
            state.copy(
                isGraphDrawerOpen = nextOpen,
                timelineViewMode = if (nextOpen) TimelineViewMode.SPEED_GRAPH else TimelineViewMode.TRACKS,
                selectedBezierSpan = span
            )
        }
    }

    private fun resolveActiveBezierSpan(state: StudioUiState): SelectedBezierSpan? {
        val current = state.selectedBezierSpan
        if (current != null) {
            val layer = state.project.layers.firstOrNull { it.id == current.layerId }
            val track = layer?.tracks?.get(current.property).orEmpty()
            if (track.any { it.id == current.startKeyframeId } && track.any { it.id == current.endKeyframeId }) {
                return current
            }
        }
        val candidates = listOfNotNull(state.selectedLayer) + state.project.layers
        for (layer in candidates) {
            for ((prop, kfs) in layer.tracks) {
                if (kfs.size >= 2) {
                    return SelectedBezierSpan(layer.id, prop, kfs[0].id, kfs[1].id)
                }
            }
        }
        return null
    }

    // --- Layer Management ---

    fun selectLayer(layerId: String?) {
        _uiState.update { it.copy(selectedLayerId = layerId) }
    }

    fun toggleLayerExpanded(layerId: String) {
        _uiState.update { state ->
            val next = if (layerId in state.expandedLayerIds) {
                state.expandedLayerIds - layerId
            } else {
                state.expandedLayerIds + layerId
            }
            state.copy(expandedLayerIds = next)
        }
    }

    fun addLayer(type: LayerType, shapeKind: ShapeKind = ShapeKind.RECTANGLE) {
        val comp = _uiState.value.project.composition
        val count = _uiState.value.project.layers.count { it.type == type } + 1
        val id = "layer_${type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
        val newLayer = when (type) {
            LayerType.TEXT -> MotionLayer(
                id = id,
                name = "نص جديد $count",
                type = LayerType.TEXT,
                x = comp.width * 0.5f,
                y = comp.height * 0.5f,
                text = "تصميم حركي دقيق",
                font = StudioFont.CAIRO,
                fontSize = 72f,
                textColorHex = "#F3F4F6"
            )
            LayerType.SHAPE -> MotionLayer(
                id = id,
                name = "${shapeKind.label} $count",
                type = LayerType.SHAPE,
                x = comp.width * 0.5f,
                y = comp.height * 0.5f,
                shapeKind = shapeKind,
                shapeWidth = if (shapeKind == ShapeKind.LINE) 360f else 180f,
                shapeHeight = if (shapeKind == ShapeKind.LINE) 6f else 180f,
                fillColorHex = if (shapeKind == ShapeKind.CIRCLE) "#22D3EE" else "#F59E0B",
                cornerRadius = if (shapeKind == ShapeKind.RECTANGLE) 6f else 0f
            )
            LayerType.NULL -> MotionLayer(
                id = id,
                name = "Null Controller $count",
                type = LayerType.NULL,
                x = comp.width * 0.5f,
                y = comp.height * 0.5f
            )
        }
        mutateProject { p -> p.copy(layers = p.layers + newLayer) }
        _uiState.update { it.copy(selectedLayerId = id, expandedLayerIds = it.expandedLayerIds + id) }
        postStatus("Added ${newLayer.name}")
    }

    fun duplicateLayer(layerId: String) {
        val source = _uiState.value.project.layers.firstOrNull { it.id == layerId } ?: return
        val newId = "layer_dup_${UUID.randomUUID().toString().take(6)}"
        val duplicatedTracks = source.tracks.mapValues { (prop, kfs) ->
            kfs.mapIndexed { idx, kf -> kf.copy(id = "kf_${newId}_${prop.name}_$idx") }
        }
        val copyLayer = source.copy(
            id = newId,
            name = "${source.name} Copy",
            x = source.x + 28f,
            y = source.y + 28f,
            tracks = duplicatedTracks
        )
        mutateProject { p ->
            val idx = p.layers.indexOfFirst { it.id == layerId }
            val list = p.layers.toMutableList()
            list.add(if (idx >= 0) idx + 1 else list.size, copyLayer)
            p.copy(layers = list)
        }
        _uiState.update { it.copy(selectedLayerId = newId) }
        postStatus("Duplicated ${source.name}")
    }

    fun deleteLayer(layerId: String) {
        val layers = _uiState.value.project.layers
        if (layers.none { it.id == layerId }) return
        mutateProject { p ->
            val remaining = p.layers
                .filterNot { it.id == layerId }
                .map { l ->
                    val cleanedParent = if (l.parentId == layerId) null else l.parentId
                    val cleanedMask = if (l.mask.trackMatteLayerId == layerId) {
                        l.mask.copy(mode = MaskMode.NONE, trackMatteLayerId = null)
                    } else l.mask
                    l.copy(parentId = cleanedParent, mask = cleanedMask)
                }
            p.copy(layers = remaining)
        }
        _uiState.update { state ->
            val nextSel = if (state.selectedLayerId == layerId) state.project.layers.lastOrNull()?.id else state.selectedLayerId
            state.copy(selectedLayerId = nextSel)
        }
        postStatus("Layer deleted")
    }

    fun moveLayerOrder(layerId: String, moveUpVisual: Boolean) {
        mutateProject { p ->
            val idx = p.layers.indexOfFirst { it.id == layerId }
            if (idx < 0) return@mutateProject p
            val targetIdx = if (moveUpVisual) idx + 1 else idx - 1
            if (targetIdx !in p.layers.indices) return@mutateProject p
            val mutable = p.layers.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(targetIdx, item)
            p.copy(layers = mutable)
        }
    }

    fun updateLayer(layerId: String, recordUndo: Boolean = true, updater: (MotionLayer) -> MotionLayer) {
        mutateProject(recordUndo = recordUndo) { p ->
            p.copy(layers = p.layers.map { if (it.id == layerId) updater(it) else it })
        }
    }

    fun setLayerParent(layerId: String, newParentId: String?) {
        val state = _uiState.value
        val byId = state.project.layers.associateBy { it.id }
        val layer = byId[layerId] ?: return
        if (TransformEngine.wouldCreateCycle(layerId, newParentId, byId)) {
            postStatus("Cannot create circular parent link")
            return
        }
        val local = TransformEngine.computeLocalTransformForNewParent(
            layer = layer,
            newParentId = newParentId,
            allLayersById = byId,
            frame = state.currentFrame.toFloat()
        )
        updateLayer(layerId) { l ->
            l.copy(
                parentId = newParentId,
                x = local.x,
                y = local.y,
                scaleX = local.scaleX,
                scaleY = local.scaleY,
                rotation = local.rotation
            )
        }
        val parentName = byId[newParentId]?.name ?: "None"
        postStatus("Parent set to $parentName")
    }

    fun setFollowDelay(layerId: String, delayFrames: Int, recordUndo: Boolean = true) {
        updateLayer(layerId, recordUndo = recordUndo) {
            it.copy(followDelayFrames = delayFrames.coerceIn(0, 60))
        }
    }

    // --- Interactive Clip & Reveal Masks (Mask Box + Track Mattes) ---

    fun setMaskMode(context: Context, layerId: String, mode: MaskMode) {
        val state = _uiState.value
        val byId = state.project.layers.associateBy { it.id }
        val layer = byId[layerId] ?: return
        val eval = TransformEngine.evaluateLayer(layer, byId, state.currentFrame.toFloat())

        updateLayer(layerId) { l ->
            when (mode) {
                MaskMode.NONE -> l.copy(mask = l.mask.copy(mode = MaskMode.NONE))
                MaskMode.BOX_WIPE -> {
                    val initMask = if (l.mask.mode == MaskMode.NONE) {
                        val (cw, ch) = OffscreenEffectsEngine.measureLayerContentSize(context, l, eval.tracking)
                        l.mask.copy(
                            mode = MaskMode.BOX_WIPE,
                            x = eval.localX,
                            y = eval.localY,
                            width = (cw + 48f).coerceIn(48f, 1600f),
                            height = (ch + 48f).coerceIn(48f, 1200f),
                            rotation = 0f
                        )
                    } else {
                        l.mask.copy(mode = MaskMode.BOX_WIPE)
                    }
                    l.copy(mask = initMask)
                }
                MaskMode.ALPHA_MATTE, MaskMode.ALPHA_INVERTED_MATTE -> {
                    val existingSource = l.mask.trackMatteLayerId?.takeIf { id ->
                        id != layerId && state.project.layers.any { it.id == id && it.type == LayerType.SHAPE }
                    }
                    val autoSource = existingSource ?: state.project.layers
                        .firstOrNull { it.id != layerId && it.type == LayerType.SHAPE }?.id
                    l.copy(mask = l.mask.copy(mode = mode, trackMatteLayerId = autoSource))
                }
            }
        }

        if (mode == MaskMode.BOX_WIPE) {
            _uiState.update { it.copy(activeTool = StageTool.MASK) }
            postStatus("Mask Box active — drag handles on stage")
        } else if (mode == MaskMode.NONE && _uiState.value.activeTool == StageTool.MASK) {
            _uiState.update { it.copy(activeTool = StageTool.SELECT) }
        } else if (mode == MaskMode.ALPHA_MATTE || mode == MaskMode.ALPHA_INVERTED_MATTE) {
            if (_uiState.value.activeTool == StageTool.MASK) {
                _uiState.update { it.copy(activeTool = StageTool.SELECT) }
            }
            postStatus("${mode.label} enabled")
        }
    }

    fun setTrackMatteSource(layerId: String, matteLayerId: String?) {
        updateLayer(layerId) { l ->
            l.copy(mask = l.mask.copy(trackMatteLayerId = matteLayerId))
        }
        val name = _uiState.value.project.layers.firstOrNull { it.id == matteLayerId }?.name ?: "None"
        postStatus("Track Matte source: $name")
    }

    fun updateMaskConfig(layerId: String, recordUndo: Boolean = true, updater: (MaskConfig) -> MaskConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            l.copy(mask = updater(l.mask))
        }
    }

    // --- Curved Spatial Motion Paths ---

    fun updateSpatialTangent(
        layerId: String,
        frame: Int,
        isOutHandle: Boolean,
        dx: Float,
        dy: Float,
        recordUndo: Boolean = false
    ) {
        updateLayer(layerId, recordUndo = recordUndo) { layer ->
            val xTrack = ensureKeyframeAtFrame(layer, AnimatableProperty.POSITION_X, frame)
            val yTrack = ensureKeyframeAtFrame(layer, AnimatableProperty.POSITION_Y, frame)

            val updatedX = xTrack.map { kf ->
                if (kf.frame == frame) {
                    if (isOutHandle) kf.copy(spatialOutTangent = dx) else kf.copy(spatialInTangent = dx)
                } else kf
            }
            val updatedY = yTrack.map { kf ->
                if (kf.frame == frame) {
                    if (isOutHandle) kf.copy(spatialOutTangent = dy) else kf.copy(spatialInTangent = dy)
                } else kf
            }
            layer.copy(
                tracks = layer.tracks +
                    (AnimatableProperty.POSITION_X to updatedX) +
                    (AnimatableProperty.POSITION_Y to updatedY)
            )
        }
    }

    fun smoothSpatialPath(layerId: String) {
        val layer = _uiState.value.project.layers.firstOrNull { it.id == layerId } ?: return
        val waypoints = SpatialPathEngine.extractWaypoints(layer)
        if (waypoints.size < 2) {
            postStatus("Need 2+ Position keyframes to curve path")
            return
        }
        updateLayer(layerId) { l ->
            var xTrack = l.tracks[AnimatableProperty.POSITION_X].orEmpty()
            var yTrack = l.tracks[AnimatableProperty.POSITION_Y].orEmpty()
            waypoints.forEach { w ->
                if (xTrack.none { it.frame == w.frame }) {
                    xTrack = (xTrack + Keyframe("kf_${l.id}_px_${w.frame}", w.frame, w.x, w.easingOut)).sortedBy { it.frame }
                }
                if (yTrack.none { it.frame == w.frame }) {
                    yTrack = (yTrack + Keyframe("kf_${l.id}_py_${w.frame}", w.frame, w.y, w.easingOut)).sortedBy { it.frame }
                }
            }

            val updatedX = xTrack.toMutableList()
            val updatedY = yTrack.toMutableList()

            for (i in waypoints.indices) {
                val curr = waypoints[i]
                val prev = waypoints.getOrNull(i - 1)
                val next = waypoints.getOrNull(i + 1)

                val (inDx, inDy, outDx, outDy) = when {
                    prev != null && next != null -> {
                        val tx = (next.x - prev.x) * 0.22f
                        val ty = (next.y - prev.y) * 0.22f
                        listOf(-tx, -ty, tx, ty)
                    }
                    next != null -> {
                        val dx = next.x - curr.x
                        val dy = next.y - curr.y
                        // Create a subtle perpendicular arc bow
                        val ox = dx * 0.3f - dy * 0.24f
                        val oy = dy * 0.3f + dx * 0.24f
                        listOf(0f, 0f, ox, oy)
                    }
                    prev != null -> {
                        val dx = curr.x - prev.x
                        val dy = curr.y - prev.y
                        val ix = -dx * 0.3f - dy * 0.24f
                        val iy = -dy * 0.3f + dx * 0.24f
                        listOf(ix, iy, 0f, 0f)
                    }
                    else -> listOf(0f, 0f, 0f, 0f)
                }

                val xi = updatedX.indexOfFirst { it.frame == curr.frame }
                if (xi >= 0) updatedX[xi] = updatedX[xi].copy(spatialInTangent = inDx, spatialOutTangent = outDx)
                val yi = updatedY.indexOfFirst { it.frame == curr.frame }
                if (yi >= 0) updatedY[yi] = updatedY[yi].copy(spatialInTangent = inDy, spatialOutTangent = outDy)
            }

            l.copy(
                tracks = l.tracks +
                    (AnimatableProperty.POSITION_X to updatedX) +
                    (AnimatableProperty.POSITION_Y to updatedY)
            )
        }
        postStatus("Curved spatial motion path applied")
    }

    fun linearizeSpatialPath(layerId: String) {
        updateLayer(layerId) { l ->
            val xTrack = l.tracks[AnimatableProperty.POSITION_X]?.map {
                it.copy(spatialInTangent = 0f, spatialOutTangent = 0f)
            }
            val yTrack = l.tracks[AnimatableProperty.POSITION_Y]?.map {
                it.copy(spatialInTangent = 0f, spatialOutTangent = 0f)
            }
            val nextTracks = l.tracks.toMutableMap().apply {
                if (xTrack != null) put(AnimatableProperty.POSITION_X, xTrack)
                if (yTrack != null) put(AnimatableProperty.POSITION_Y, yTrack)
            }
            l.copy(tracks = nextTracks)
        }
        postStatus("Spatial path reset to linear")
    }

    private fun ensureKeyframeAtFrame(
        layer: MotionLayer,
        property: AnimatableProperty,
        frame: Int
    ): List<Keyframe> {
        val existing = layer.tracks[property].orEmpty()
        if (existing.any { it.frame == frame }) return existing
        val evaluatedVal = TransformEngine.evaluateProperty(layer, property, frame.toFloat())
        val newKf = Keyframe(
            id = "kf_${layer.id}_${property.name}_${UUID.randomUUID().toString().take(5)}",
            frame = frame,
            value = evaluatedVal,
            easingOut = CubicBezierEasing.EASY_EASE
        )
        return (existing + newKf).sortedBy { it.frame }
    }

    // --- Animatable Property & Keyframe Mutations ---

    fun setPropertyValueAtCurrentFrame(
        layerId: String,
        property: AnimatableProperty,
        newValue: Float,
        recordUndo: Boolean = true
    ) {
        val frame = _uiState.value.currentFrame
        updateLayer(layerId, recordUndo = recordUndo) { layer ->
            val sanitized = when (property) {
                AnimatableProperty.OPACITY -> newValue.coerceIn(0f, 100f)
                AnimatableProperty.SHATTER_PROGRESS -> newValue.coerceIn(0f, 100f)
                AnimatableProperty.SLICE_SPLIT_DISTANCE -> newValue.coerceAtLeast(0f)
                AnimatableProperty.MASK_WIDTH -> newValue.coerceAtLeast(4f)
                AnimatableProperty.MASK_HEIGHT -> newValue.coerceAtLeast(4f)
                AnimatableProperty.MASK_FEATHER -> newValue.coerceIn(0f, 80f)
                AnimatableProperty.TRACKING -> ArabicTextEngine.safeTrackingPx(layer.text, newValue)
                AnimatableProperty.GLOW_INTENSITY -> newValue.coerceIn(0f, 200f)
                AnimatableProperty.GLOW_RADIUS -> newValue.coerceIn(0f, 80f)
                AnimatableProperty.TRIM_START, AnimatableProperty.TRIM_END -> newValue.coerceIn(0f, 100f)
                AnimatableProperty.TRIM_OFFSET -> newValue.coerceIn(-360f, 360f)
                AnimatableProperty.SHAKE_AMPLITUDE -> newValue.coerceIn(0f, 200f)
                AnimatableProperty.SHAKE_ROTATION -> newValue.coerceIn(0f, 45f)
                else -> newValue
            }
            val existingTrack = layer.tracks[property]
            if (existingTrack.isNullOrEmpty()) {
                layer.withBaseValue(property, sanitized)
            } else {
                val atFrameIdx = existingTrack.indexOfFirst { it.frame == frame }
                val updatedTrack = if (atFrameIdx >= 0) {
                    existingTrack.toMutableList().apply {
                        this[atFrameIdx] = this[atFrameIdx].copy(value = sanitized)
                    }
                } else {
                    (existingTrack + Keyframe(
                        id = "kf_${layer.id}_${property.name}_${UUID.randomUUID().toString().take(5)}",
                        frame = frame,
                        value = sanitized,
                        easingOut = CubicBezierEasing.EASY_EASE
                    )).sortedBy { it.frame }
                }
                layer.withBaseValue(property, sanitized)
                    .copy(tracks = layer.tracks + (property to updatedTrack))
            }
        }
    }

    fun moveAnchorZeroJump(layerId: String, deltaAnchorX: Float, deltaAnchorY: Float, recordUndo: Boolean = false) {
        val state = _uiState.value
        val byId = state.project.layers.associateBy { it.id }
        val layer = byId[layerId] ?: return
        val evaluated = TransformEngine.evaluateLayer(layer, byId, state.currentFrame.toFloat())
        val (compDx, compDy) = TransformEngine.computeAnchorMoveCompensation(
            deltaAnchorX = deltaAnchorX,
            deltaAnchorY = deltaAnchorY,
            localRotationDeg = evaluated.localRotation,
            localScaleXPercent = evaluated.localScaleX,
            localScaleYPercent = evaluated.localScaleY
        )
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            val newAx = l.anchorX + deltaAnchorX
            val newAy = l.anchorY + deltaAnchorY
            val newTracks = l.tracks.toMutableMap()
            newTracks[AnimatableProperty.POSITION_X]?.let { kfs ->
                newTracks[AnimatableProperty.POSITION_X] = kfs.map { it.copy(value = it.value + compDx) }
            }
            newTracks[AnimatableProperty.POSITION_Y]?.let { kfs ->
                newTracks[AnimatableProperty.POSITION_Y] = kfs.map { it.copy(value = it.value + compDy) }
            }
            l.copy(
                anchorX = newAx,
                anchorY = newAy,
                x = l.x + compDx,
                y = l.y + compDy,
                tracks = newTracks
            )
        }
    }

    fun togglePropertyStopwatch(layerId: String, property: AnimatableProperty) {
        val state = _uiState.value
        val layer = state.project.layers.firstOrNull { it.id == layerId } ?: return
        if (property == AnimatableProperty.TRACKING && ArabicTextEngine.containsArabic(layer.text)) {
            postStatus("Tracking is locked to 0 on Arabic text")
            return
        }
        val frame = state.currentFrame
        val currentVal = TransformEngine.evaluateProperty(layer, property, frame.toFloat())
        val existing = layer.tracks[property].orEmpty()

        if (existing.isEmpty()) {
            val newKf = Keyframe(
                id = "kf_${layer.id}_${property.name}_${UUID.randomUUID().toString().take(5)}",
                frame = frame,
                value = currentVal,
                easingOut = CubicBezierEasing.EASY_EASE
            )
            updateLayer(layerId) { l ->
                l.copy(tracks = l.tracks + (property to listOf(newKf)))
            }
            _uiState.update {
                it.copy(
                    expandedLayerIds = it.expandedLayerIds + layerId,
                    selectedKeyframe = SelectedKeyframeRef(layerId, property, newKf.id)
                )
            }
        } else {
            updateLayer(layerId) { l ->
                l.withBaseValue(property, currentVal)
                    .copy(tracks = l.tracks - property)
            }
        }
    }

    fun toggleKeyframeAtCurrentFrame(layerId: String, property: AnimatableProperty) {
        val state = _uiState.value
        val layer = state.project.layers.firstOrNull { it.id == layerId } ?: return
        if (property == AnimatableProperty.TRACKING && ArabicTextEngine.containsArabic(layer.text)) {
            postStatus("Tracking is locked to 0 on Arabic text")
            return
        }
        val frame = state.currentFrame
        val existing = layer.tracks[property].orEmpty()
        val atFrame = existing.firstOrNull { it.frame == frame }

        if (atFrame != null) {
            val remaining = existing.filterNot { it.id == atFrame.id }
            val baked = TransformEngine.evaluateProperty(layer, property, frame.toFloat())
            updateLayer(layerId) { l ->
                val nextTracks = if (remaining.isEmpty()) l.tracks - property else l.tracks + (property to remaining)
                l.withBaseValue(property, baked).copy(tracks = nextTracks)
            }
            if (state.selectedKeyframe?.keyframeId == atFrame.id) {
                _uiState.update { it.copy(selectedKeyframe = null) }
            }
        } else {
            val currentVal = TransformEngine.evaluateProperty(layer, property, frame.toFloat())
            val newKf = Keyframe(
                id = "kf_${layer.id}_${property.name}_${UUID.randomUUID().toString().take(5)}",
                frame = frame,
                value = currentVal,
                easingOut = CubicBezierEasing.EASY_EASE
            )
            val updated = (existing + newKf).sortedBy { it.frame }
            updateLayer(layerId) { l ->
                l.copy(tracks = l.tracks + (property to updated))
            }
            _uiState.update {
                it.copy(
                    expandedLayerIds = it.expandedLayerIds + layerId,
                    selectedKeyframe = SelectedKeyframeRef(layerId, property, newKf.id)
                )
            }
        }
    }

    fun selectKeyframe(layerId: String, property: AnimatableProperty, keyframeId: String) {
        val layer = _uiState.value.project.layers.firstOrNull { it.id == layerId }
        val track = layer?.tracks?.get(property).orEmpty()
        val idx = track.indexOfFirst { it.id == keyframeId }
        val span = when {
            idx >= 0 && idx < track.lastIndex ->
                SelectedBezierSpan(layerId, property, track[idx].id, track[idx + 1].id)
            idx > 0 ->
                SelectedBezierSpan(layerId, property, track[idx - 1].id, track[idx].id)
            else -> _uiState.value.selectedBezierSpan
        }
        _uiState.update {
            it.copy(
                selectedLayerId = layerId,
                selectedKeyframe = SelectedKeyframeRef(layerId, property, keyframeId),
                selectedBezierSpan = span
            )
        }
    }

    fun selectBezierSpan(layerId: String, property: AnimatableProperty, startKfId: String, endKfId: String, openGraph: Boolean = true) {
        _uiState.update {
            it.copy(
                selectedLayerId = layerId,
                selectedBezierSpan = SelectedBezierSpan(layerId, property, startKfId, endKfId),
                isGraphDrawerOpen = if (openGraph) true else it.isGraphDrawerOpen,
                timelineViewMode = if (openGraph) TimelineViewMode.SPEED_GRAPH else it.timelineViewMode
            )
        }
    }

    fun moveKeyframeFrame(
        layerId: String,
        property: AnimatableProperty,
        keyframeId: String,
        newFrame: Int,
        recordUndo: Boolean = false
    ) {
        val maxFrame = (_uiState.value.project.composition.durationFrames - 1).coerceAtLeast(0)
        val snapped = snapFrameToMarkersIfEnabled(newFrame.coerceIn(0, maxFrame))
        updateLayer(layerId, recordUndo = recordUndo) { layer ->
            val track = layer.tracks[property].orEmpty()
            if (track.any { it.id != keyframeId && it.frame == snapped }) return@updateLayer layer
            val updated = track.map { kf ->
                if (kf.id == keyframeId) kf.copy(frame = snapped) else kf
            }.sortedBy { it.frame }
            layer.copy(tracks = layer.tracks + (property to updated))
        }
    }

    fun updateSpanEasing(easing: CubicBezierEasing, recordUndo: Boolean = false) {
        val span = _uiState.value.selectedBezierSpan ?: return
        val clean = CubicBezierEasing(
            x1 = easing.x1.coerceIn(0f, 1f),
            y1 = easing.y1.coerceIn(-0.6f, 1.8f),
            x2 = easing.x2.coerceIn(0f, 1f),
            y2 = easing.y2.coerceIn(-0.6f, 1.8f)
        )
        updateLayer(span.layerId, recordUndo = recordUndo) { layer ->
            val track = layer.tracks[span.property].orEmpty()
            val startFrame = track.firstOrNull { it.id == span.startKeyframeId }?.frame
            val updated = track.map { kf ->
                if (kf.id == span.startKeyframeId) kf.copy(easingOut = clean) else kf
            }
            val nextTracks = layer.tracks.toMutableMap()
            nextTracks[span.property] = updated
            // Keep paired spatial POSITION_X / POSITION_Y temporal easing in sync at the same start frame
            if (startFrame != null && (span.property == AnimatableProperty.POSITION_X || span.property == AnimatableProperty.POSITION_Y)) {
                val mate = if (span.property == AnimatableProperty.POSITION_X) AnimatableProperty.POSITION_Y else AnimatableProperty.POSITION_X
                layer.tracks[mate]?.let { mateTrack ->
                    nextTracks[mate] = mateTrack.map { kf ->
                        if (kf.frame == startFrame) kf.copy(easingOut = clean) else kf
                    }
                }
            }
            layer.copy(tracks = nextTracks)
        }
    }

    fun copySelectedKeyframe() {
        val sel = _uiState.value.selectedKeyframe ?: return
        val layer = _uiState.value.project.layers.firstOrNull { it.id == sel.layerId } ?: return
        val kf = layer.tracks[sel.property]?.firstOrNull { it.id == sel.keyframeId } ?: return
        _uiState.update {
            it.copy(clipboardKeyframe = ClipboardKeyframe(sel.property, kf.value, kf.easingOut))
        }
        postStatus("Copied ${sel.property.shortLabel} keyframe")
    }

    fun pasteKeyframeAtPlayhead() {
        val clip = _uiState.value.clipboardKeyframe ?: return
        val layerId = _uiState.value.selectedLayerId ?: return
        val frame = _uiState.value.currentFrame
        val newKfId = "kf_${layerId}_${clip.property.name}_${UUID.randomUUID().toString().take(5)}"
        updateLayer(layerId) { layer ->
            val track = layer.tracks[clip.property].orEmpty().filterNot { it.frame == frame }
            val updated = (track + Keyframe(newKfId, frame, clip.value, clip.easingOut)).sortedBy { it.frame }
            layer.copy(tracks = layer.tracks + (clip.property to updated))
        }
        _uiState.update {
            it.copy(selectedKeyframe = SelectedKeyframeRef(layerId, clip.property, newKfId))
        }
        postStatus("Pasted ${clip.property.shortLabel} @ F$frame")
    }

    fun deleteSelectedKeyframe() {
        val sel = _uiState.value.selectedKeyframe ?: return
        val layer = _uiState.value.project.layers.firstOrNull { it.id == sel.layerId } ?: return
        val track = layer.tracks[sel.property].orEmpty()
        val remaining = track.filterNot { it.id == sel.keyframeId }
        val currentVal = TransformEngine.evaluateProperty(layer, sel.property, _uiState.value.currentFrame.toFloat())
        updateLayer(sel.layerId) { l ->
            val nextTracks = if (remaining.isEmpty()) l.tracks - sel.property else l.tracks + (sel.property to remaining)
            l.withBaseValue(sel.property, currentVal).copy(tracks = nextTracks)
        }
        _uiState.update { it.copy(selectedKeyframe = null) }
        postStatus("Deleted keyframe")
    }

    fun jumpToAdjacentKeyframe(layerId: String, property: AnimatableProperty, forward: Boolean) {
        pause()
        val layer = _uiState.value.project.layers.firstOrNull { it.id == layerId } ?: return
        val track = layer.tracks[property].orEmpty()
        val cur = _uiState.value.currentFrame
        val target = if (forward) {
            track.firstOrNull { it.frame > cur }?.frame
        } else {
            track.lastOrNull { it.frame < cur }?.frame
        }
        if (target != null) {
            setCurrentFrame(target)
        }
    }

    // --- Arabic-Safe Word Splitting ---

    fun splitSelectedTextIntoWords(context: Context) {
        val state = _uiState.value
        val source = state.selectedLayer ?: return
        if (source.type != LayerType.TEXT) return
        val byId = state.project.layers.associateBy { it.id }
        val words = ArabicTextEngine.splitLayerIntoWordLayers(
            context = context,
            source = source,
            allLayersById = byId,
            frame = state.currentFrame.toFloat(),
            idFactory = { idx -> "layer_word_${idx}_${UUID.randomUUID().toString().take(5)}" }
        )
        if (words.size <= 1) {
            postStatus("Need at least 2 words to split")
            return
        }
        mutateProject { p ->
            val idx = p.layers.indexOfFirst { it.id == source.id }
            val updated = p.layers.toMutableList()
            if (idx >= 0) {
                updated.removeAt(idx)
                updated.addAll(idx, words)
            } else {
                updated.addAll(words)
            }
            val finalLayers = updated.map { l ->
                if (l.parentId == source.id) l.copy(parentId = words.first().id) else l
            }
            p.copy(layers = finalLayers)
        }
        val rtlTag = if (ArabicTextEngine.isEffectivelyRtl(source.text, source.textDirection)) "RTL" else "LTR"
        _uiState.update {
            it.copy(
                selectedLayerId = words.first().id,
                expandedLayerIds = it.expandedLayerIds + words.first().id
            )
        }
        postStatus("Split into ${words.size} $rtlTag word layers")
    }

    // --- Quick Layout Helpers ---

    fun alignSelectedToCanvas(context: Context, target: AlignCanvasTarget) {
        val state = _uiState.value
        val layer = state.selectedLayer ?: return
        val comp = state.project.composition
        val byId = state.project.layers.associateBy { it.id }
        val evaluated = TransformEngine.evaluateLayer(layer, byId, state.currentFrame.toFloat())
        val (w, h) = OffscreenEffectsEngine.measureLayerContentSize(context, layer, evaluated.tracking)
        val aabb = TransformEngine.computeWorldAabb(w * 0.5f, h * 0.5f, evaluated.contentToWorld)

        var worldDx = 0f
        var worldDy = 0f
        when (target) {
            AlignCanvasTarget.CENTER_BOTH -> {
                worldDx = comp.width * 0.5f - aabb.centerX
                worldDy = comp.height * 0.5f - aabb.centerY
            }
            AlignCanvasTarget.CENTER_X -> worldDx = comp.width * 0.5f - aabb.centerX
            AlignCanvasTarget.CENTER_Y -> worldDy = comp.height * 0.5f - aabb.centerY
            AlignCanvasTarget.LEFT -> worldDx = 0f - aabb.left
            AlignCanvasTarget.RIGHT -> worldDx = comp.width.toFloat() - aabb.right
            AlignCanvasTarget.TOP -> worldDy = 0f - aabb.top
            AlignCanvasTarget.BOTTOM -> worldDy = comp.height.toFloat() - aabb.bottom
        }
        applyWorldDeltaToLayer(layer.id, worldDx, worldDy)
        postStatus("Aligned: ${target.label}")
    }

    fun snapSelectedEdgeToParent(context: Context, edge: ParentEdgeSnap) {
        val state = _uiState.value
        val layer = state.selectedLayer ?: return
        val parentId = layer.parentId ?: run {
            postStatus("Assign a Parent layer first")
            return
        }
        val byId = state.project.layers.associateBy { it.id }
        val parent = byId[parentId] ?: return
        val frame = state.currentFrame.toFloat()
        val childEval = TransformEngine.evaluateLayer(layer, byId, frame)
        val parentEval = TransformEngine.evaluateLayer(parent, byId, (frame - layer.followDelayFrames).coerceAtLeast(0f))

        val (cw, ch) = OffscreenEffectsEngine.measureLayerContentSize(context, layer, childEval.tracking)
        val (pw, ph) = OffscreenEffectsEngine.measureLayerContentSize(context, parent, parentEval.tracking)
        val childBox = TransformEngine.computeWorldAabb(cw * 0.5f, ch * 0.5f, childEval.contentToWorld)
        val parentBox = TransformEngine.computeWorldAabb(pw * 0.5f, ph * 0.5f, parentEval.contentToWorld)

        val gap = 12f
        val (worldDx, worldDy) = when (edge) {
            ParentEdgeSnap.LEFT_OF_PARENT -> (parentBox.left - gap - childBox.right) to (parentBox.centerY - childBox.centerY)
            ParentEdgeSnap.RIGHT_OF_PARENT -> (parentBox.right + gap - childBox.left) to (parentBox.centerY - childBox.centerY)
            ParentEdgeSnap.ABOVE_PARENT -> (parentBox.centerX - childBox.centerX) to (parentBox.top - gap - childBox.bottom)
            ParentEdgeSnap.BELOW_PARENT -> (parentBox.centerX - childBox.centerX) to (parentBox.bottom + gap - childBox.top)
        }
        applyWorldDeltaToLayer(layer.id, worldDx, worldDy)
        postStatus("${edge.label} of ${parent.name}")
    }

    fun rotateSelectedRelativeToParent(deltaDeg: Float) {
        val state = _uiState.value
        val layer = state.selectedLayer ?: return
        val curRot = TransformEngine.evaluateProperty(layer, AnimatableProperty.ROTATION, state.currentFrame.toFloat())
        val snapped = ((curRot + deltaDeg) / 15f).roundToInt() * 15f
        setPropertyValueAtCurrentFrame(layer.id, AnimatableProperty.ROTATION, snapped)
        postStatus("Rotation ${snapped.toInt()}°")
    }

    fun applyWorldDeltaToLayer(layerId: String, worldDx: Float, worldDy: Float, recordUndo: Boolean = true) {
        val state = _uiState.value
        val byId = state.project.layers.associateBy { it.id }
        val layer = byId[layerId] ?: return
        val frame = state.currentFrame.toFloat()

        val parentWorld = if (layer.parentId != null) {
            val parent = byId[layer.parentId]
            if (parent != null) {
                TransformEngine.evaluateLayer(parent, byId, (frame - layer.followDelayFrames).coerceAtLeast(0f)).pivotToWorld
            } else null
        } else null

        val (localDx, localDy) = if (parentWorld != null) {
            val inv = parentWorld.invert()
            inv?.mapVector(worldDx, worldDy) ?: (worldDx to worldDy)
        } else {
            worldDx to worldDy
        }

        val curX = TransformEngine.evaluateProperty(layer, AnimatableProperty.POSITION_X, frame)
        val curY = TransformEngine.evaluateProperty(layer, AnimatableProperty.POSITION_Y, frame)
        setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.POSITION_X, curX + localDx, recordUndo = recordUndo)
        setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.POSITION_Y, curY + localDy, recordUndo = false)
    }

    // --- Effect & Layer Property Convenience Updates ---

    fun updateSliceEffect(layerId: String, recordUndo: Boolean = true, updater: (SliceEffectConfig) -> SliceEffectConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            l.copy(sliceEffect = updater(l.sliceEffect))
        }
    }

    fun updateShatterEffect(layerId: String, recordUndo: Boolean = true, updater: (ShatterEffectConfig) -> ShatterEffectConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            l.copy(shatterEffect = updater(l.shatterEffect))
        }
    }

    fun setLayerBlendMode(layerId: String, mode: LayerBlendMode) {
        updateLayer(layerId) { l -> l.copy(blendMode = mode) }
        postStatus("Blend Mode: ${mode.label}")
    }

    fun updateGlowEffect(layerId: String, recordUndo: Boolean = true, updater: (GlowEffectConfig) -> GlowEffectConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            val next = updater(l.glowEffect)
            l.copy(
                glowEffect = next.copy(
                    intensity = next.intensity.coerceIn(0f, 200f),
                    radius = next.radius.coerceIn(0f, 80f)
                )
            )
        }
    }

    fun updateTrimPath(layerId: String, recordUndo: Boolean = true, updater: (TrimPathConfig) -> TrimPathConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            val wasEnabled = l.trimPath.enabled
            val next = updater(l.trimPath)
            val needsAutoStroke = !wasEnabled && next.enabled && l.type == LayerType.SHAPE &&
                l.shapeKind != ShapeKind.LINE && l.strokeWidth <= 0.1f
            l.copy(
                strokeWidth = if (needsAutoStroke) 6f else l.strokeWidth,
                trimPath = next.copy(
                    start = next.start.coerceIn(0f, 100f),
                    end = next.end.coerceIn(0f, 100f),
                    offset = next.offset.coerceIn(-360f, 360f)
                )
            )
        }
    }

    fun updateEchoEffect(layerId: String, recordUndo: Boolean = true, updater: (EchoEffectConfig) -> EchoEffectConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            val wasEnabled = l.echoEffect.enabled
            val rawNext = updater(l.echoEffect)
            val resolvedCopies = if (!wasEnabled && rawNext.enabled && rawNext.copies == 0) {
                3
            } else {
                rawNext.copies.coerceIn(0, 10)
            }
            l.copy(
                echoEffect = rawNext.copy(
                    copies = resolvedCopies,
                    delayFrames = rawNext.delayFrames.coerceIn(0.5f, 10f),
                    decay = rawNext.decay.coerceIn(0.1f, 0.95f)
                )
            )
        }
    }

    fun updateShakeEffect(layerId: String, recordUndo: Boolean = true, updater: (ShakeEffectConfig) -> ShakeEffectConfig) {
        updateLayer(layerId, recordUndo = recordUndo) { l ->
            val wasEnabled = l.shakeEffect.enabled
            val rawNext = updater(l.shakeEffect)
            val resolvedAmp = if (!wasEnabled && rawNext.enabled && rawNext.amplitude <= 0.01f && rawNext.rotation <= 0.01f) {
                12f
            } else {
                rawNext.amplitude.coerceIn(0f, 200f)
            }
            l.copy(
                shakeEffect = rawNext.copy(
                    amplitude = resolvedAmp,
                    frequency = rawNext.frequency.coerceIn(0.1f, 30f),
                    rotation = rawNext.rotation.coerceIn(0f, 45f)
                )
            )
        }
    }

    fun updateTextContent(layerId: String, newText: String) {
        updateLayer(layerId) { l ->
            val safeTrack = ArabicTextEngine.safeTrackingPx(newText, l.tracking)
            val cleanedTracks = if (ArabicTextEngine.containsArabic(newText)) {
                l.tracks - AnimatableProperty.TRACKING
            } else l.tracks
            l.copy(text = newText, tracking = safeTrack, tracks = cleanedTracks)
        }
    }

    fun setFont(layerId: String, font: StudioFont) {
        updateLayer(layerId) { it.copy(font = font, customFontId = null, customFontName = null) }
    }

    fun setCustomFont(layerId: String, importedFont: ImportedFont) {
        updateLayer(layerId) {
            it.copy(customFontId = importedFont.id, customFontName = importedFont.displayName)
        }
    }

    fun importCustomFont(context: Context, uri: Uri, applyToLayerId: String?) {
        val appCtx = context.applicationContext
        postStatus("Importing font...")
        viewModelScope.launch {
            CustomFontRepository.importFontFromUri(appCtx, uri).onSuccess { imported ->
                val updatedList = CustomFontRepository.listImportedFonts(appCtx)
                _uiState.update { it.copy(importedFonts = updatedList) }
                if (!applyToLayerId.isNullOrBlank()) {
                    setCustomFont(applyToLayerId, imported)
                }
                postStatus("Imported font '${imported.displayName}'")
            }.onFailure { err ->
                postStatus("Font import failed: ${err.message ?: "invalid file"}")
            }
        }
    }

    fun deleteImportedFont(context: Context, fontId: String) {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            CustomFontRepository.deleteImportedFont(appCtx, fontId).onSuccess {
                val updatedList = CustomFontRepository.listImportedFonts(appCtx)
                _uiState.update { it.copy(importedFonts = updatedList) }
                mutateProject(recordUndo = false) { project ->
                    project.copy(
                        layers = project.layers.map { l ->
                            if (l.customFontId == fontId) l.copy(customFontId = null, customFontName = null) else l
                        }
                    )
                }
                postStatus("Custom font removed")
            }.onFailure { err ->
                postStatus("Could not remove font: ${err.message}")
            }
        }
    }

    fun setTextDirection(layerId: String, mode: TextDirectionMode) {
        updateLayer(layerId) { it.copy(textDirection = mode) }
    }

    fun setTextAlign(layerId: String, align: TextAlignMode) {
        updateLayer(layerId) { it.copy(textAlign = align) }
    }

    // --- Project JSON & Reset ---

    fun setJsonDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showJsonDialog = visible) }
    }

    fun exportProjectJson(): String = ProjectSerializer.toJson(_uiState.value.project)

    fun importProjectJson(context: Context, jsonText: String): Result<Unit> {
        return ProjectSerializer.fromJson(jsonText).map { imported ->
            pause()
            mutateProject { imported }
            audioPlayer.load(
                context.applicationContext,
                imported.audioTrack.uriString,
                imported.audioTrack.volume,
                imported.audioTrack.muted
            )
            _uiState.update {
                it.copy(
                    selectedLayerId = imported.layers.lastOrNull()?.id,
                    currentFrame = 0,
                    selectedKeyframe = null,
                    selectedBezierSpan = null,
                    selectedMarkerId = null,
                    showJsonDialog = false
                )
            }
            postStatus("Project JSON loaded")
        }
    }

    fun resetToStarterScene() {
        pause()
        audioPlayer.release()
        val starter = StarterSceneFactory.createDefaultProject()
        mutateProject { starter }
        _uiState.update {
            it.copy(
                selectedLayerId = "layer_arabic_title",
                currentFrame = 34,
                activeTool = StageTool.SELECT,
                expandedLayerIds = setOf("layer_arabic_title"),
                selectedKeyframe = null,
                selectedMarkerId = null,
                selectedBezierSpan = SelectedBezierSpan(
                    layerId = "layer_arabic_title",
                    property = AnimatableProperty.POSITION_X,
                    startKeyframeId = "kf_title_x_0",
                    endKeyframeId = "kf_title_x_1"
                ),
                stageZoom = 1f,
                stagePanX = 0f,
                stagePanY = 0f
            )
        }
        postStatus("Starter scene restored")
    }

    // --- Read-Only Export Pipelines (PNG Sequence .zip, After Effects .jsx, MP4 Preview) ---

    fun setExportDialogVisible(visible: Boolean) {
        if (!visible && _uiState.value.isExporting) return
        _uiState.update { state ->
            if (visible) {
                val comp = state.project.composition
                state.copy(
                    showExportDialog = true,
                    exportError = null,
                    pngExportConfig = state.pngExportConfig.copy(
                        fps = comp.fps,
                        customBackgroundHex = comp.backgroundColorHex
                    ),
                    mp4ExportConfig = state.mp4ExportConfig.copy(
                        fps = comp.fps,
                        customBackgroundHex = comp.backgroundColorHex
                    )
                )
            } else {
                state.copy(showExportDialog = false, exportError = null)
            }
        }
    }

    fun setExportTab(tab: ExportTab) {
        if (_uiState.value.isExporting) return
        _uiState.update { it.copy(activeExportTab = tab, exportError = null) }
    }

    fun updatePngExportConfig(updater: (PngExportConfig) -> PngExportConfig) {
        if (_uiState.value.isExporting) return
        _uiState.update { it.copy(pngExportConfig = updater(it.pngExportConfig), exportError = null) }
    }

    fun updateMp4ExportConfig(updater: (Mp4ExportConfig) -> Mp4ExportConfig) {
        if (_uiState.value.isExporting) return
        _uiState.update { it.copy(mp4ExportConfig = updater(it.mp4ExportConfig), exportError = null) }
    }

    fun clearExportResult() {
        if (_uiState.value.isExporting) return
        _uiState.update { it.copy(exportArtifact = null, exportError = null, exportProgress = null) }
    }

    fun startPngSequenceExport(context: Context) {
        if (_uiState.value.isExporting) return
        pause()
        val appContext = context.applicationContext
        val projectSnapshot = _uiState.value.project
        val configSnapshot = _uiState.value.pngExportConfig

        _uiState.update {
            it.copy(
                isExporting = true,
                exportArtifact = null,
                exportError = null,
                exportProgress = ExportProgress(0, projectSnapshot.composition.durationFrames, "Initializing PNG pipeline...", 0L, null)
            )
        }

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val result = ExportRenderer.exportPngSequenceZip(
                context = appContext,
                project = projectSnapshot,
                config = configSnapshot,
                onProgress = { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
            )
            handleExportCompletion(result)
        }
    }

    fun startAfterEffectsJsxExport(context: Context) {
        if (_uiState.value.isExporting) return
        pause()
        val appContext = context.applicationContext
        val projectSnapshot = _uiState.value.project

        _uiState.update {
            it.copy(
                isExporting = true,
                exportArtifact = null,
                exportError = null,
                exportProgress = ExportProgress(0, 1, "Generating strict ES3 ExtendScript...", 0L, null)
            )
        }

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val result = AfterEffectsJsxExporter.exportJsxFile(appContext, projectSnapshot)
            handleExportCompletion(result)
        }
    }

    fun startMp4PreviewExport(context: Context) {
        if (_uiState.value.isExporting) return
        pause()
        val appContext = context.applicationContext
        val projectSnapshot = _uiState.value.project
        val configSnapshot = _uiState.value.mp4ExportConfig

        _uiState.update {
            it.copy(
                isExporting = true,
                exportArtifact = null,
                exportError = null,
                exportProgress = ExportProgress(0, projectSnapshot.composition.durationFrames, "Initializing H.264 encoder...", 0L, null)
            )
        }

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val result = Mp4PreviewExporter.exportMp4Preview(
                context = appContext,
                project = projectSnapshot,
                config = configSnapshot,
                onProgress = { progress ->
                    _uiState.update { it.copy(exportProgress = progress) }
                }
            )
            handleExportCompletion(result)
        }
    }

    private fun handleExportCompletion(result: Result<com.example.engine.ExportArtifact>) {
        result.onSuccess { artifact ->
            _uiState.update {
                it.copy(
                    isExporting = false,
                    exportProgress = null,
                    exportArtifact = artifact,
                    exportError = null
                )
            }
            postStatus("Export ready: ${artifact.suggestedFileName}")
        }.onFailure { err ->
            if (err is CancellationException) {
                _uiState.update {
                    it.copy(isExporting = false, exportProgress = null, exportError = null)
                }
            } else {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = null,
                        exportError = err.message ?: "Export failed"
                    )
                }
                postStatus("Export failed")
            }
        }
    }

    fun cancelActiveExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update {
            it.copy(
                isExporting = false,
                exportProgress = null,
                exportError = null
            )
        }
        postStatus("Export cancelled")
    }

    fun saveArtifactToSaf(context: Context, targetUri: Uri) {
        val artifact = _uiState.value.exportArtifact ?: return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val res = ExportFileHelper.copyFileToSafUri(appContext, artifact.file, targetUri)
            res.onSuccess {
                postStatus("Saved ${artifact.suggestedFileName}")
            }.onFailure { err ->
                _uiState.update { it.copy(exportError = "Save failed: ${err.message}") }
            }
        }
    }

    fun saveArtifactToDownloads(context: Context) {
        val artifact = _uiState.value.exportArtifact ?: return
        val appContext = context.applicationContext
        viewModelScope.launch {
            val res = ExportFileHelper.saveToDownloadsMediaStore(appContext, artifact)
            res.onSuccess { path ->
                postStatus("Saved to $path")
            }.onFailure { err ->
                _uiState.update { it.copy(exportError = err.message ?: "Could not save to Downloads") }
            }
        }
    }

    fun shareArtifact(context: Context) {
        val artifact = _uiState.value.exportArtifact ?: return
        val res = ExportFileHelper.launchShareIntent(context, artifact)
        res.onFailure { err ->
            _uiState.update { it.copy(exportError = "Share failed: ${err.message}") }
        }
    }

    // --- Optional AI Motion Assistant (Manual-First, Collapsed by Default, Zero Auto-Edits) ---

    fun refreshApiKeyStatus(context: Context) {
        val hasKey = SecureApiKeyStore.hasKey(context)
        val masked = SecureApiKeyStore.getMaskedKey(context)
        _uiState.update {
            it.copy(
                hasGeminiApiKey = hasKey,
                maskedApiKey = masked,
                showApiKeyEditor = if (!hasKey) true else it.showApiKeyEditor
            )
        }
    }

    fun toggleAssistantDrawer(context: Context) {
        selectRailTab(context, ToolRailTab.IDEAS)
    }

    fun setAssistantDrawerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isAssistantDrawerOpen = open,
                activeRailTab = if (open) ToolRailTab.IDEAS else if (it.activeRailTab == ToolRailTab.IDEAS) null else it.activeRailTab
            )
        }
    }

    fun setApiKeyEditorVisible(visible: Boolean) {
        _uiState.update { it.copy(showApiKeyEditor = visible, assistantError = null) }
    }

    fun saveGeminiApiKey(context: Context, rawKey: String): Boolean {
        val res = SecureApiKeyStore.saveApiKey(context, rawKey)
        return res.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        hasGeminiApiKey = true,
                        maskedApiKey = SecureApiKeyStore.getMaskedKey(context),
                        showApiKeyEditor = false,
                        assistantError = null
                    )
                }
                postStatus("Gemini API key encrypted locally")
                true
            },
            onFailure = { err ->
                _uiState.update { it.copy(assistantError = err.message ?: "Invalid API key") }
                false
            }
        )
    }

    fun clearGeminiApiKey(context: Context) {
        assistantJob?.cancel()
        SecureApiKeyStore.clearApiKey(context)
        _uiState.update {
            it.copy(
                hasGeminiApiKey = false,
                maskedApiKey = null,
                showApiKeyEditor = true,
                isAssistantLoading = false,
                assistantError = null
            )
        }
        postStatus("API key cleared — 100% offline mode")
    }

    fun setAssistantMode(mode: AssistantMode) {
        _uiState.update { it.copy(assistantMode = mode, assistantError = null) }
    }

    fun setAssistantPrompt(prompt: String) {
        _uiState.update { it.copy(assistantPrompt = prompt) }
    }

    fun setDraftTargetSelectedOnly(selectedOnly: Boolean) {
        _uiState.update { it.copy(draftTargetSelectedOnly = selectedOnly) }
    }

    fun cancelAssistantRequest() {
        assistantJob?.cancel()
        assistantJob = null
        _uiState.update { it.copy(isAssistantLoading = false) }
    }

    fun submitAssistantPrompt(
        context: Context,
        overridePrompt: String? = null,
        overrideMode: AssistantMode? = null
    ) {
        val state = _uiState.value
        val mode = overrideMode ?: state.assistantMode
        val prompt = (overridePrompt ?: state.assistantPrompt).trim()
        if (prompt.isBlank()) {
            _uiState.update { it.copy(assistantError = "Describe a motion goal or tap a quick chip above.") }
            return
        }

        val apiKey = SecureApiKeyStore.loadApiKey(context)
        if (apiKey.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    hasGeminiApiKey = false,
                    maskedApiKey = null,
                    showApiKeyEditor = true,
                    assistantMode = mode,
                    assistantPrompt = prompt,
                    assistantError = "Add your Gemini API key above to use Motion Ideas. All manual tools work offline without a key."
                )
            }
            return
        }

        val projectSnapshot = state.project
        val currentFrameSnapshot = state.currentFrame
        val selectedLayerIdSnapshot = state.selectedLayerId

        // Read-only lightweight context (layers, text, aspect ratio, fps, duration, markers — zero audio bytes)
        val contextJson = MotionAssistantContextBuilder.buildContextJson(
            project = projectSnapshot,
            currentFrame = currentFrameSnapshot,
            selectedLayerId = selectedLayerIdSnapshot
        )

        val targetIds = if (mode == AssistantMode.DRAFT) {
            val unlocked = projectSnapshot.layers.filter { !it.locked }
            val scoped = if (state.draftTargetSelectedOnly && selectedLayerIdSnapshot != null) {
                unlocked.filter { it.id == selectedLayerIdSnapshot }
            } else {
                unlocked
            }
            if (scoped.isEmpty()) {
                _uiState.update {
                    it.copy(
                        assistantMode = mode,
                        assistantPrompt = prompt,
                        assistantError = if (state.selectedLayer?.locked == true) {
                            "Selected layer '${state.selectedLayer?.name}' is locked. Unlock it or switch target to All Unlocked."
                        } else {
                            "No unlocked layer available for Keyframe Draft."
                        }
                    )
                }
                return
            }
            scoped.map { it.id }
        } else {
            emptyList()
        }

        assistantJob?.cancel()
        _uiState.update {
            it.copy(
                assistantMode = mode,
                assistantPrompt = prompt,
                isAssistantLoading = true,
                assistantError = null,
                pendingDraft = if (mode == AssistantMode.DRAFT) null else it.pendingDraft
            )
        }

        assistantJob = viewModelScope.launch {
            if (mode == AssistantMode.IDEAS) {
                // Mode A: Text advice only — strictly zero project mutations
                val res = GeminiMotionClient.requestMotionIdeas(apiKey, contextJson, prompt)
                res.onSuccess { ideas ->
                    _uiState.update {
                        it.copy(
                            isAssistantLoading = false,
                            assistantIdeas = ideas,
                            assistantError = null
                        )
                    }
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        _uiState.update {
                            it.copy(
                                isAssistantLoading = false,
                                assistantError = err.message ?: "Could not fetch motion ideas."
                            )
                        }
                    }
                }
            } else {
                // Mode B: Structured JSON -> strict validation -> Preview ONLY (never auto-apply)
                val rawRes = GeminiMotionClient.requestKeyframeDraftJson(
                    apiKey = apiKey,
                    contextJson = contextJson,
                    userGoal = prompt,
                    targetLayerIds = targetIds
                )
                rawRes.onSuccess { rawJson ->
                    val validated = MotionDraftValidator.parseDraftJson(rawJson).fold(
                        onSuccess = { spec ->
                            MotionDraftValidator.validateDraftSpec(
                                spec = spec,
                                project = _uiState.value.project,
                                allowedLayerIds = targetIds.toSet()
                            )
                        },
                        onFailure = { Result.failure(it) }
                    )
                    validated.onSuccess { draft ->
                        _uiState.update {
                            it.copy(
                                isAssistantLoading = false,
                                pendingDraft = draft,
                                assistantError = null
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isAssistantLoading = false,
                                pendingDraft = null,
                                assistantError = "Draft validation failed: ${err.message}"
                            )
                        }
                    }
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        _uiState.update {
                            it.copy(
                                isAssistantLoading = false,
                                assistantError = err.message ?: "Could not generate keyframe draft."
                            )
                        }
                    }
                }
            }
        }
    }

    fun applyPendingDraft() {
        val draft = _uiState.value.pendingDraft ?: return
        pause()
        // Single atomic Undo entry wrapping the entire multi-layer draft; never touches locked layers, audio, or markers
        mutateProject(recordUndo = true) { current ->
            MotionDraftValidator.applyValidatedDraft(current, draft)
        }
        val editedIds = draft.layerEdits.map { it.layerId }.toSet()
        _uiState.update {
            it.copy(
                pendingDraft = null,
                expandedLayerIds = it.expandedLayerIds + editedIds
            )
        }
        postStatus("Draft applied (${draft.totalKeyframesCount} keyframes · 1 Undo step)")
    }

    fun discardPendingDraft() {
        _uiState.update { it.copy(pendingDraft = null) }
    }

    // --- Project Library, Debounced Auto-Save & .framecut SAF Backup ---

    fun initializeWorkspace(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        refreshApiKeyStatus(appCtx)
        if (workspaceInitialized) return
        workspaceInitialized = true

        viewModelScope.launch {
            val fonts = CustomFontRepository.listImportedFonts(appCtx)
            _uiState.update { it.copy(importedFonts = fonts) }
            val existingList = ProjectRepository.listProjects(appCtx)
            if (existingList.isEmpty()) {
                val starter = _uiState.value.project
                val id = _uiState.value.activeProjectId
                ProjectRepository.saveProject(appCtx, id, starter)
                ProjectRepository.setLastActiveProjectId(appCtx, id)
                val refreshed = ProjectRepository.listProjects(appCtx)
                _uiState.update {
                    it.copy(
                        activeProjectId = id,
                        savedProjects = refreshed,
                        lastAutoSavedMs = refreshed.firstOrNull { m -> m.id == id }?.lastModifiedMs
                    )
                }
            } else {
                val lastId = ProjectRepository.getLastActiveProjectId(appCtx)
                val targetMeta = existingList.firstOrNull { it.id == lastId } ?: existingList.first()
                val loaded = ProjectRepository.loadProject(appCtx, targetMeta.id)
                loaded.onSuccess { proj ->
                    applyLoadedProjectState(appCtx, targetMeta.id, proj, existingList)
                }.onFailure {
                    _uiState.update { it.copy(savedProjects = existingList) }
                }
            }
        }
    }

    private fun scheduleDebouncedAutoSave() {
        val ctx = appContextRef ?: return
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DEBOUNCE_MS)
            performAutoSave(ctx)
        }
    }

    fun flushAutoSaveImmediately(context: Context) {
        val ctx = context.applicationContext
        appContextRef = ctx
        autoSaveJob?.cancel()
        val idSnapshot = _uiState.value.activeProjectId
        val projectSnapshot = _uiState.value.project
        viewModelScope.launch {
            withContext(NonCancellable) {
                ProjectRepository.saveProject(ctx, idSnapshot, projectSnapshot).onSuccess { savedMeta ->
                    ProjectRepository.setLastActiveProjectId(ctx, savedMeta.id)
                    val list = ProjectRepository.listProjects(ctx)
                    _uiState.update {
                        it.copy(savedProjects = list, lastAutoSavedMs = savedMeta.lastModifiedMs)
                    }
                }
            }
        }
    }

    private suspend fun performAutoSave(ctx: Context) {
        val idSnapshot = _uiState.value.activeProjectId
        val projectSnapshot = _uiState.value.project
        ProjectRepository.saveProject(ctx, idSnapshot, projectSnapshot).onSuccess { savedMeta ->
            ProjectRepository.setLastActiveProjectId(ctx, savedMeta.id)
            val list = ProjectRepository.listProjects(ctx)
            _uiState.update {
                it.copy(savedProjects = list, lastAutoSavedMs = savedMeta.lastModifiedMs)
            }
        }
    }

    fun setProjectsDialogVisible(visible: Boolean, context: Context? = null) {
        if (visible && context != null) {
            val ctx = context.applicationContext
            appContextRef = ctx
            viewModelScope.launch {
                performAutoSave(ctx)
                val list = ProjectRepository.listProjects(ctx)
                _uiState.update { it.copy(savedProjects = list, showProjectsDialog = true) }
            }
        } else {
            _uiState.update { it.copy(showProjectsDialog = visible) }
        }
    }

    fun createNewProject(
        context: Context,
        name: String,
        aspectRatio: AspectRatioPreset,
        fps: Int,
        durationFrames: Int
    ) {
        val ctx = context.applicationContext
        appContextRef = ctx
        pause()
        viewModelScope.launch {
            performAutoSave(ctx)
            val newId = ProjectRepository.generateNewProjectId()
            val newProject = ProjectRepository.createBlankProject(name, aspectRatio, fps, durationFrames)
            ProjectRepository.saveProject(ctx, newId, newProject).onSuccess {
                ProjectRepository.setLastActiveProjectId(ctx, newId)
                val list = ProjectRepository.listProjects(ctx)
                applyLoadedProjectState(ctx, newId, newProject, list)
                _uiState.update { it.copy(showProjectsDialog = false) }
                postStatus("Created '${newProject.name}'")
            }.onFailure { err ->
                postStatus("Could not create project: ${err.message}")
            }
        }
    }

    fun openSavedProject(context: Context, projectId: String) {
        val ctx = context.applicationContext
        appContextRef = ctx
        pause()
        viewModelScope.launch {
            performAutoSave(ctx)
            ProjectRepository.loadProject(ctx, projectId).onSuccess { loaded ->
                ProjectRepository.setLastActiveProjectId(ctx, projectId)
                val list = ProjectRepository.listProjects(ctx)
                applyLoadedProjectState(ctx, projectId, loaded, list)
                _uiState.update { it.copy(showProjectsDialog = false) }
                postStatus("Opened '${loaded.name}'")
            }.onFailure { err ->
                postStatus("Failed to open project: ${err.message}")
            }
        }
    }

    fun renameSavedProject(context: Context, projectId: String, newNameRaw: String) {
        val cleanName = newNameRaw.trim().take(48)
        if (cleanName.isBlank()) return
        val ctx = context.applicationContext
        appContextRef = ctx
        viewModelScope.launch {
            if (projectId == _uiState.value.activeProjectId) {
                val updated = _uiState.value.project.copy(name = cleanName)
                _uiState.update { it.copy(project = updated) }
                ProjectRepository.saveProject(ctx, projectId, updated)
            } else {
                ProjectRepository.loadProject(ctx, projectId).onSuccess { loaded ->
                    ProjectRepository.saveProject(ctx, projectId, loaded.copy(name = cleanName))
                }
            }
            val list = ProjectRepository.listProjects(ctx)
            _uiState.update { it.copy(savedProjects = list) }
            postStatus("Renamed to '$cleanName'")
        }
    }

    fun duplicateSavedProject(context: Context, projectId: String) {
        val ctx = context.applicationContext
        appContextRef = ctx
        viewModelScope.launch {
            val source = if (projectId == _uiState.value.activeProjectId) {
                Result.success(_uiState.value.project)
            } else {
                ProjectRepository.loadProject(ctx, projectId)
            }
            source.onSuccess { proj ->
                val copyId = ProjectRepository.generateNewProjectId()
                val copyProj = proj.copy(name = "${proj.name} Copy".take(48))
                ProjectRepository.saveProject(ctx, copyId, copyProj).onSuccess {
                    val list = ProjectRepository.listProjects(ctx)
                    _uiState.update { it.copy(savedProjects = list) }
                    postStatus("Duplicated '${proj.name}'")
                }
            }
        }
    }

    fun deleteSavedProject(context: Context, projectId: String) {
        val ctx = context.applicationContext
        appContextRef = ctx
        viewModelScope.launch {
            val deletingActive = projectId == _uiState.value.activeProjectId
            ProjectRepository.deleteProject(ctx, projectId).onSuccess {
                var remaining = ProjectRepository.listProjects(ctx)
                if (deletingActive) {
                    if (remaining.isEmpty()) {
                        val freshId = ProjectRepository.generateNewProjectId()
                        val freshProj = StarterSceneFactory.createDefaultProject()
                        ProjectRepository.saveProject(ctx, freshId, freshProj)
                        ProjectRepository.setLastActiveProjectId(ctx, freshId)
                        remaining = ProjectRepository.listProjects(ctx)
                        applyLoadedProjectState(ctx, freshId, freshProj, remaining)
                    } else {
                        val nextMeta = remaining.first()
                        val nextProj = ProjectRepository.loadProject(ctx, nextMeta.id)
                            .getOrElse { StarterSceneFactory.createDefaultProject() }
                        ProjectRepository.setLastActiveProjectId(ctx, nextMeta.id)
                        applyLoadedProjectState(ctx, nextMeta.id, nextProj, remaining)
                    }
                } else {
                    _uiState.update { it.copy(savedProjects = remaining) }
                }
                postStatus("Project deleted")
            }.onFailure { err ->
                postStatus("Delete failed: ${err.message}")
            }
        }
    }

    fun exportProjectBackup(context: Context, targetUri: Uri) {
        val ctx = context.applicationContext
        val projectSnapshot = _uiState.value.project
        viewModelScope.launch {
            ProjectRepository.exportProjectToUri(ctx, projectSnapshot, targetUri)
                .onSuccess { postStatus("Exported .framecut backup") }
                .onFailure { err -> postStatus("Backup failed: ${err.message}") }
        }
    }

    fun importProjectBackup(context: Context, sourceUri: Uri) {
        val ctx = context.applicationContext
        appContextRef = ctx
        pause()
        viewModelScope.launch {
            performAutoSave(ctx)
            ProjectRepository.importProjectFromUri(ctx, sourceUri).onSuccess { imported ->
                val newId = ProjectRepository.generateNewProjectId()
                ProjectRepository.saveProject(ctx, newId, imported).onSuccess {
                    ProjectRepository.setLastActiveProjectId(ctx, newId)
                    val list = ProjectRepository.listProjects(ctx)
                    applyLoadedProjectState(ctx, newId, imported, list)
                    _uiState.update { it.copy(showProjectsDialog = false) }
                    postStatus("Imported '${imported.name}'")
                }
            }.onFailure { err ->
                postStatus("Invalid .framecut / .kinegraph file: ${err.message}")
            }
        }
    }

    private fun applyLoadedProjectState(
        appCtx: Context,
        projectId: String,
        project: StudioProject,
        savedList: List<SavedProjectMeta>
    ) {
        undoStack.clear()
        redoStack.clear()
        audioPlayer.load(
            appCtx,
            project.audioTrack.uriString,
            project.audioTrack.volume,
            project.audioTrack.muted
        )
        preSoloVisibility = emptyMap()
        val firstSel = project.layers.lastOrNull()?.id
        _uiState.update {
            it.copy(
                activeProjectId = projectId,
                project = project,
                savedProjects = savedList,
                lastAutoSavedMs = savedList.firstOrNull { m -> m.id == projectId }?.lastModifiedMs,
                selectedLayerId = firstSel,
                expandedLayerIds = setOfNotNull(firstSel),
                soloLayerId = null,
                currentFrame = 0,
                isPlaying = false,
                selectedKeyframe = null,
                selectedBezierSpan = null,
                selectedMarkerId = null,
                pendingDraft = null,
                stageZoom = 1f,
                stagePanX = 0f,
                stagePanY = 0f,
                canUndo = false,
                canRedo = false,
                undoDepth = 0,
                redoDepth = 0
            )
        }
    }

    // --- Adaptive Tablet / Phone Workspace Ergonomics ---

    fun toggleLeftPanelCollapsed() {
        _uiState.update { it.copy(isLeftPanelCollapsed = !it.isLeftPanelCollapsed) }
    }

    fun toggleRightPanelCollapsed() {
        _uiState.update { it.copy(isRightPanelCollapsed = !it.isRightPanelCollapsed) }
    }

    fun resizeLeftPanelBy(deltaDp: Float) {
        _uiState.update {
            it.copy(leftPanelWidthDp = (it.leftPanelWidthDp + deltaDp).coerceIn(170f, 340f))
        }
    }

    fun resizeRightPanelBy(deltaDp: Float) {
        _uiState.update {
            it.copy(rightPanelWidthDp = (it.rightPanelWidthDp + deltaDp).coerceIn(220f, 380f))
        }
    }

    fun resizeTimelineHeightBy(deltaDp: Float) {
        _uiState.update {
            it.copy(timelineHeightDp = (it.timelineHeightDp + deltaDp).coerceIn(160f, 440f))
        }
    }

    fun toggleCompactSheet(mode: CompactSheetMode) {
        _uiState.update { state ->
            val next = if (state.compactSheetMode == mode) CompactSheetMode.NONE else mode
            val span = if (next == CompactSheetMode.GRAPH) resolveActiveBezierSpan(state) else state.selectedBezierSpan
            state.copy(compactSheetMode = next, selectedBezierSpan = span)
        }
    }

    fun closeCompactSheet() {
        _uiState.update { it.copy(compactSheetMode = CompactSheetMode.NONE) }
    }
}
