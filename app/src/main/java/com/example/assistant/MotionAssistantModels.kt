package com.example.assistant

import com.example.model.AnimatableProperty
import com.example.model.Keyframe

enum class AssistantMode(val label: String, val subtitle: String) {
    IDEAS("Motion Ideas", "Advice Only"),
    DRAFT("Keyframe Draft", "Opt-In Preview")
}

data class QuickPromptChip(
    val id: String,
    val label: String,
    val prompt: String,
    val preferredMode: AssistantMode? = null
)

val AssistantQuickChips = listOf(
    QuickPromptChip(
        id = "chip_3_concepts",
        label = "Suggest 3 visual concepts",
        prompt = "Suggest 3 distinct, concise motion-design concepts tailored to my current layers and markers.",
        preferredMode = AssistantMode.IDEAS
    ),
    QuickPromptChip(
        id = "chip_sync_markers",
        label = "Sync entrance to my markers",
        prompt = "Design a staggered entrance synced precisely to my composition beat markers with clean follow-through.",
        preferredMode = null
    ),
    QuickPromptChip(
        id = "chip_bezier_curves",
        label = "Recommend Bezier speed curves",
        prompt = "Recommend exact Cubic-Bezier speed curve handles (x1, y1, x2, y2) and frame durations for each layer.",
        preferredMode = AssistantMode.IDEAS
    ),
    QuickPromptChip(
        id = "chip_slice_shatter",
        label = "Where to use Slice/Shatter here",
        prompt = "Advise where Slice or Voronoi Shatter transitions would add impact on these layers without cluttering readability.",
        preferredMode = AssistantMode.IDEAS
    )
)

data class BezierSuggestion(
    val label: String,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float
)

data class MotionIdeaConcept(
    val title: String,
    val summary: String,
    val typographyAndAnchor: String,
    val parentingAndDelay: String,
    val effectsTiming: String,
    val bezierCurves: List<BezierSuggestion>
)

data class MotionIdeasResponse(
    val overview: String,
    val concepts: List<MotionIdeaConcept>
)

// --- Mode B: Raw & Strictly Validated Editable Keyframe Draft ---

data class RawKeyframeDraft(
    val frame: Int,
    val value: Float,
    val easeX1: Float,
    val easeY1: Float,
    val easeX2: Float,
    val easeY2: Float
)

data class RawTrackDraft(
    val propertyName: String,
    val keyframes: List<RawKeyframeDraft>
)

data class RawLayerDraftEdit(
    val layerId: String,
    val rationale: String,
    val followDelayFrames: Int?,
    val enableSlice: Boolean?,
    val sliceCutAngleDeg: Float?,
    val enableShatter: Boolean?,
    val tracks: List<RawTrackDraft>
)

data class RawMotionDraftSpec(
    val summary: String,
    val layerEdits: List<RawLayerDraftEdit>
)

data class ValidatedLayerEdit(
    val layerId: String,
    val layerName: String,
    val rationale: String,
    val followDelayFrames: Int?,
    val enableSlice: Boolean?,
    val sliceCutAngleDeg: Float?,
    val enableShatter: Boolean?,
    val tracks: Map<AnimatableProperty, List<Keyframe>>
)

data class ValidatedMotionDraft(
    val summary: String,
    val layerEdits: List<ValidatedLayerEdit>,
    val skippedLockedLayers: List<String>,
    val sanitizationNotes: List<String>
) {
    val totalKeyframesCount: Int
        get() = layerEdits.sumOf { edit -> edit.tracks.values.sumOf { it.size } }
}
