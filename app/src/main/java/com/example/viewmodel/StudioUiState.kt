package com.example.viewmodel

import com.example.assistant.AssistantMode
import com.example.assistant.MotionIdeasResponse
import com.example.assistant.ValidatedMotionDraft
import com.example.engine.ExportArtifact
import com.example.engine.ExportProgress
import com.example.engine.ExportTab
import com.example.engine.Mp4ExportConfig
import com.example.engine.PngExportConfig
import com.example.engine.SnapGuideLine
import com.example.engine.StarterSceneFactory
import com.example.model.AnimatableProperty
import com.example.model.CubicBezierEasing
import com.example.model.ImportedFont
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.SavedProjectMeta
import com.example.model.StudioProject

enum class StageTool(val label: String, val shortcut: String) {
    SELECT("Transform", "V"),
    PIVOT("Pivot", "Y"),
    MASK("Mask", "K"),
    PATH("Path", "P"),
    PAN("Pan", "H")
}

enum class ToolRailTab(val label: String) {
    LAYERS("Layers"),
    EDIT("Edit"),
    FX("FX"),
    MASK("Mask"),
    IDEAS("Ideas")
}

enum class TimelineViewMode(val label: String) {
    TRACKS("Tracks"),
    SPEED_GRAPH("Speed Graph")
}

enum class InspectorTab(val label: String) {
    CONTENT("Type / Layer"),
    TRANSFORM("Transform"),
    EFFECTS("Effects")
}

enum class CompactDockTab(val label: String) {
    TIMELINE("Timeline"),
    LAYERS("Layers"),
    INSPECTOR("Inspector"),
    GRAPH("Bezier")
}

enum class CompactSheetMode(val label: String) {
    NONE("None"),
    LAYERS("Layers"),
    INSPECTOR("Inspector"),
    GRAPH("Bezier")
}

enum class AlignCanvasTarget(val label: String) {
    CENTER_BOTH("Center"),
    CENTER_X("Center X"),
    CENTER_Y("Center Y"),
    LEFT("Left"),
    RIGHT("Right"),
    TOP("Top"),
    BOTTOM("Bottom")
}

enum class ParentEdgeSnap(val label: String) {
    LEFT_OF_PARENT("Snap Left"),
    RIGHT_OF_PARENT("Snap Right"),
    ABOVE_PARENT("Snap Top"),
    BELOW_PARENT("Snap Bottom")
}

data class SelectedKeyframeRef(
    val layerId: String,
    val property: AnimatableProperty,
    val keyframeId: String
)

data class SelectedBezierSpan(
    val layerId: String,
    val property: AnimatableProperty,
    val startKeyframeId: String,
    val endKeyframeId: String
)

data class ClipboardKeyframe(
    val property: AnimatableProperty,
    val value: Float,
    val easingOut: CubicBezierEasing
)

data class StudioUiState(
    val project: StudioProject = StarterSceneFactory.createDefaultProject(),
    val selectedLayerId: String? = "layer_arabic_title",
    val currentFrame: Int = 34,
    val isPlaying: Boolean = false,
    val activeTool: StageTool = StageTool.SELECT,
    val uniformScaleLock: Boolean = true,
    val showSafeGuides: Boolean = true,
    val showCheckerboard: Boolean = false,
    val snappingEnabled: Boolean = true,
    val activeSnapGuides: List<SnapGuideLine> = emptyList(),
    val stageZoom: Float = 1f,
    val stagePanX: Float = 0f,
    val stagePanY: Float = 0f,
    val timelineZoomPxPerFrame: Float = 8f,
    val expandedLayerIds: Set<String> = setOf("layer_arabic_title"),
    val inspectorTab: InspectorTab = InspectorTab.CONTENT,
    val compactDockTab: CompactDockTab = CompactDockTab.TIMELINE,
    val isGraphDrawerOpen: Boolean = false,
    val selectedKeyframe: SelectedKeyframeRef? = null,
    val selectedBezierSpan: SelectedBezierSpan? = SelectedBezierSpan(
        layerId = "layer_arabic_title",
        property = AnimatableProperty.POSITION_X,
        startKeyframeId = "kf_title_x_0",
        endKeyframeId = "kf_title_x_1"
    ),
    val clipboardKeyframe: ClipboardKeyframe? = null,
    val selectedMarkerId: String? = null,
    val isDecodingAudio: Boolean = false,
    val showJsonDialog: Boolean = false,
    val showExportDialog: Boolean = false,
    val activeExportTab: ExportTab = ExportTab.PNG_SEQUENCE,
    val pngExportConfig: PngExportConfig = PngExportConfig(),
    val mp4ExportConfig: Mp4ExportConfig = Mp4ExportConfig(),
    val isExporting: Boolean = false,
    val exportProgress: ExportProgress? = null,
    val exportArtifact: ExportArtifact? = null,
    val exportError: String? = null,
    val isAssistantDrawerOpen: Boolean = false,
    val hasGeminiApiKey: Boolean = false,
    val maskedApiKey: String? = null,
    val showApiKeyEditor: Boolean = false,
    val assistantMode: AssistantMode = AssistantMode.IDEAS,
    val assistantPrompt: String = "",
    val isAssistantLoading: Boolean = false,
    val assistantError: String? = null,
    val assistantIdeas: MotionIdeasResponse? = null,
    val pendingDraft: ValidatedMotionDraft? = null,
    val draftTargetSelectedOnly: Boolean = true,
    val activeProjectId: String = "proj_starter",
    val savedProjects: List<SavedProjectMeta> = emptyList(),
    val importedFonts: List<ImportedFont> = emptyList(),
    val showProjectsDialog: Boolean = false,
    val lastAutoSavedMs: Long? = null,
    val activeRailTab: ToolRailTab? = null,
    val timelineViewMode: TimelineViewMode = TimelineViewMode.TRACKS,
    val soloLayerId: String? = null,
    val isLeftPanelCollapsed: Boolean = false,
    val isRightPanelCollapsed: Boolean = false,
    val leftPanelWidthDp: Float = 236f,
    val rightPanelWidthDp: Float = 340f,
    val timelineHeightDp: Float = 250f,
    val compactSheetMode: CompactSheetMode = CompactSheetMode.NONE,
    val statusMessage: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoDepth: Int = 0,
    val redoDepth: Int = 0
) {
    val selectedLayer: MotionLayer?
        get() = project.layers.firstOrNull { it.id == selectedLayerId }

    val activeTrackMatteSourceIds: Set<String>
        get() = project.layers.mapNotNull { layer ->
            val m = layer.mask
            if (layer.visible && (m.mode == MaskMode.ALPHA_MATTE || m.mode == MaskMode.ALPHA_INVERTED_MATTE)) {
                m.trackMatteLayerId
            } else null
        }.toSet()
}
