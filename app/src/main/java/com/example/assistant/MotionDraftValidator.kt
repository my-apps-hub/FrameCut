package com.example.assistant

import com.example.engine.ArabicTextEngine
import com.example.model.AnimatableProperty
import com.example.model.CubicBezierEasing
import com.example.model.Keyframe
import com.example.model.MotionLayer
import com.example.model.StudioProject
import org.json.JSONObject
import java.util.UUID

/**
 * Strictly parses, validates, and sanitizes Mode B AI Keyframe Drafts against KineGraph's
 * exact project schema before previewing or applying.
 * Guarantees:
 * - Locked layers are NEVER modified.
 * - Arabic RTL text layers NEVER receive non-zero Tracking keyframes.
 * - Audio track and user beat markers are NEVER touched.
 * - All frames, values, Follow Delay, and Cubic-Bezier handles are strictly bounded.
 */
object MotionDraftValidator {

    fun parseDraftJson(rawJson: String): Result<RawMotionDraftSpec> = runCatching {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleaned)
        val summary = root.optString("summary", "").trim()
            .ifBlank { "Proposed keyframe draft" }
            .take(240)

        val editsArr = root.optJSONArray("layerEdits")
            ?: error("Draft JSON is missing 'layerEdits' array.")

        val layerEdits = buildList {
            for (i in 0 until editsArr.length()) {
                val obj = editsArr.optJSONObject(i) ?: continue
                val layerId = obj.optString("layerId", "").trim()
                if (layerId.isBlank()) continue
                val rationale = obj.optString("rationale", "").trim().take(180)
                val followDelay = if (obj.has("followDelayFrames") && !obj.isNull("followDelayFrames")) {
                    obj.optInt("followDelayFrames")
                } else null
                val enableSlice = if (obj.has("enableSlice") && !obj.isNull("enableSlice")) {
                    obj.optBoolean("enableSlice")
                } else null
                val sliceCutAngle = if (obj.has("sliceCutAngleDeg") && !obj.isNull("sliceCutAngleDeg")) {
                    obj.optDouble("sliceCutAngleDeg").toFloat()
                } else null
                val enableShatter = if (obj.has("enableShatter") && !obj.isNull("enableShatter")) {
                    obj.optBoolean("enableShatter")
                } else null

                val tracksArr = obj.optJSONArray("tracks")
                val tracks = buildList {
                    if (tracksArr != null) {
                        for (tIdx in 0 until tracksArr.length()) {
                            val tObj = tracksArr.optJSONObject(tIdx) ?: continue
                            val propName = tObj.optString("property", "").trim()
                            val kfsArr = tObj.optJSONArray("keyframes") ?: continue
                            val kfs = buildList {
                                for (kIdx in 0 until kfsArr.length()) {
                                    val kObj = kfsArr.optJSONObject(kIdx) ?: continue
                                    if (!kObj.has("frame") || !kObj.has("value")) continue
                                    val frame = kObj.optInt("frame", -1)
                                    val value = kObj.optDouble("value", Double.NaN).toFloat()
                                    if (value.isNaN() || value.isInfinite()) continue
                                    add(
                                        RawKeyframeDraft(
                                            frame = frame,
                                            value = value,
                                            easeX1 = kObj.optDouble("easeX1", 0.42).toFloat(),
                                            easeY1 = kObj.optDouble("easeY1", 0.0).toFloat(),
                                            easeX2 = kObj.optDouble("easeX2", 0.58).toFloat(),
                                            easeY2 = kObj.optDouble("easeY2", 1.0).toFloat()
                                        )
                                    )
                                }
                            }
                            if (propName.isNotBlank() && kfs.isNotEmpty()) {
                                add(RawTrackDraft(propName, kfs))
                            }
                        }
                    }
                }

                add(
                    RawLayerDraftEdit(
                        layerId = layerId,
                        rationale = rationale,
                        followDelayFrames = followDelay,
                        enableSlice = enableSlice,
                        sliceCutAngleDeg = sliceCutAngle,
                        enableShatter = enableShatter,
                        tracks = tracks
                    )
                )
            }
        }

        RawMotionDraftSpec(summary = summary, layerEdits = layerEdits)
    }

    fun validateDraftSpec(
        spec: RawMotionDraftSpec,
        project: StudioProject,
        allowedLayerIds: Set<String>? = null
    ): Result<ValidatedMotionDraft> = runCatching {
        val layersById = project.layers.associateBy { it.id }
        val maxFrame = (project.composition.durationFrames - 1).coerceAtLeast(1)
        val skippedLocked = mutableListOf<String>()
        val notes = mutableListOf<String>()
        val validEdits = mutableListOf<ValidatedLayerEdit>()

        for (rawEdit in spec.layerEdits) {
            val layer = layersById[rawEdit.layerId]
            if (layer == null) {
                notes += "Ignored unknown layer ID '${rawEdit.layerId}'."
                continue
            }
            if (allowedLayerIds != null && layer.id !in allowedLayerIds) {
                notes += "Skipped '${layer.name}' (outside selected target scope)."
                continue
            }
            if (layer.locked) {
                skippedLocked += layer.name
                continue
            }

            val validatedTracks = linkedMapOf<AnimatableProperty, List<Keyframe>>()
            var autoEnableSlice = rawEdit.enableSlice
            var autoEnableShatter = rawEdit.enableShatter

            for (rawTrack in rawEdit.tracks) {
                val prop = AnimatableProperty.entries.firstOrNull {
                    it.name.equals(rawTrack.propertyName, ignoreCase = true)
                }
                if (prop == null) {
                    notes += "Ignored unknown property '${rawTrack.propertyName}' on '${layer.name}'."
                    continue
                }
                if (prop == AnimatableProperty.TRACKING && ArabicTextEngine.containsArabic(layer.text)) {
                    notes += "Blocked Tracking keyframes on Arabic layer '${layer.name}' to keep letters connected."
                    continue
                }

                val dedupedByFrame = linkedMapOf<Int, Keyframe>()
                rawTrack.keyframes
                    .sortedBy { it.frame }
                    .forEach { rkf ->
                        if (rkf.value.isNaN() || rkf.value.isInfinite()) return@forEach
                        val safeFrame = rkf.frame.coerceIn(0, maxFrame)
                        val safeVal = sanitizePropertyValue(prop, rkf.value, layer)
                        val safeEase = sanitizeEasing(rkf.easeX1, rkf.easeY1, rkf.easeX2, rkf.easeY2)
                        dedupedByFrame[safeFrame] = Keyframe(
                            id = "kf_ai_${layer.id.take(8)}_${prop.name.take(6)}_${safeFrame}_${UUID.randomUUID().toString().take(4)}",
                            frame = safeFrame,
                            value = safeVal,
                            easingOut = safeEase
                        )
                    }

                val finalKfs = dedupedByFrame.values.sortedBy { it.frame }
                if (finalKfs.isNotEmpty()) {
                    validatedTracks[prop] = finalKfs
                    if (prop == AnimatableProperty.SLICE_SPLIT_DISTANCE || prop == AnimatableProperty.SLICE_SLIDE_OFFSET) {
                        autoEnableSlice = true
                    }
                    if (prop == AnimatableProperty.SHATTER_PROGRESS) {
                        autoEnableShatter = true
                    }
                }
            }

            val safeFollowDelay = rawEdit.followDelayFrames?.coerceIn(0, 60)?.takeIf {
                !layer.parentId.isNullOrBlank()
            }
            val safeSliceAngle = rawEdit.sliceCutAngleDeg
                ?.takeIf { !it.isNaN() && !it.isInfinite() }
                ?.coerceIn(-180f, 180f)

            val hasAnyChange = validatedTracks.isNotEmpty() ||
                safeFollowDelay != null ||
                autoEnableSlice != null ||
                autoEnableShatter != null

            if (hasAnyChange) {
                validEdits += ValidatedLayerEdit(
                    layerId = layer.id,
                    layerName = layer.name,
                    rationale = rawEdit.rationale.ifBlank { "Animated ${validatedTracks.size} track(s)" },
                    followDelayFrames = safeFollowDelay,
                    enableSlice = autoEnableSlice,
                    sliceCutAngleDeg = safeSliceAngle,
                    enableShatter = autoEnableShatter,
                    tracks = validatedTracks
                )
            }
        }

        require(validEdits.isNotEmpty()) {
            if (skippedLocked.isNotEmpty()) {
                "All targeted layers are locked (${skippedLocked.joinToString(", ")}). Unlock a layer first to apply a draft."
            } else {
                "Draft contained no valid keyframe edits matching your active layers."
            }
        }

        ValidatedMotionDraft(
            summary = spec.summary,
            layerEdits = validEdits,
            skippedLockedLayers = skippedLocked,
            sanitizationNotes = notes
        )
    }

    /**
     * Applies a validated draft onto unlocked layers as standard manual keyframes.
     * Strictly preserves locked layers, existing audio track, and user beat markers.
     */
    fun applyValidatedDraft(project: StudioProject, draft: ValidatedMotionDraft): StudioProject {
        val editsById = draft.layerEdits.associateBy { it.layerId }
        val updatedLayers = project.layers.map { layer ->
            val edit = editsById[layer.id]
            if (edit == null || layer.locked) {
                layer
            } else {
                var next = layer
                if (edit.followDelayFrames != null && !layer.parentId.isNullOrBlank()) {
                    next = next.copy(followDelayFrames = edit.followDelayFrames.coerceIn(0, 60))
                }
                if (edit.enableSlice != null || edit.sliceCutAngleDeg != null) {
                    next = next.copy(
                        sliceEffect = next.sliceEffect.copy(
                            enabled = edit.enableSlice ?: next.sliceEffect.enabled,
                            cutAngleDeg = edit.sliceCutAngleDeg ?: next.sliceEffect.cutAngleDeg
                        )
                    )
                }
                if (edit.enableShatter != null) {
                    next = next.copy(
                        shatterEffect = next.shatterEffect.copy(enabled = edit.enableShatter)
                    )
                }
                if (edit.tracks.isNotEmpty()) {
                    val mergedTracks = next.tracks.toMutableMap()
                    edit.tracks.forEach { (prop, kfs) ->
                        mergedTracks[prop] = kfs
                        next = next.withBaseValue(prop, kfs.first().value)
                    }
                    next = next.copy(tracks = mergedTracks)
                }
                next
            }
        }

        // Audio track and beat markers are intentionally untouched
        return project.copy(layers = updatedLayers)
    }

    private fun sanitizePropertyValue(prop: AnimatableProperty, raw: Float, layer: MotionLayer): Float {
        return when (prop) {
            AnimatableProperty.OPACITY -> raw.coerceIn(0f, 100f)
            AnimatableProperty.SHATTER_PROGRESS -> raw.coerceIn(0f, 100f)
            AnimatableProperty.SLICE_SPLIT_DISTANCE -> raw.coerceIn(0f, 400f)
            AnimatableProperty.SLICE_SLIDE_OFFSET -> raw.coerceIn(-400f, 400f)
            AnimatableProperty.SCALE_X, AnimatableProperty.SCALE_Y -> raw.coerceIn(0f, 500f)
            AnimatableProperty.ROTATION, AnimatableProperty.MASK_ROTATION -> raw.coerceIn(-1080f, 1080f)
            AnimatableProperty.POSITION_X, AnimatableProperty.MASK_X -> raw.coerceIn(-3000f, 5000f)
            AnimatableProperty.POSITION_Y, AnimatableProperty.MASK_Y -> raw.coerceIn(-3000f, 5000f)
            AnimatableProperty.MASK_WIDTH -> raw.coerceIn(4f, 3000f)
            AnimatableProperty.MASK_HEIGHT -> raw.coerceIn(4f, 3000f)
            AnimatableProperty.MASK_FEATHER -> raw.coerceIn(0f, 80f)
            AnimatableProperty.TRACKING -> ArabicTextEngine.safeTrackingPx(layer.text, raw.coerceIn(-10f, 80f))
            AnimatableProperty.GLOW_INTENSITY -> raw.coerceIn(0f, 200f)
            AnimatableProperty.GLOW_RADIUS -> raw.coerceIn(0f, 80f)
            AnimatableProperty.TRIM_START, AnimatableProperty.TRIM_END -> raw.coerceIn(0f, 100f)
            AnimatableProperty.TRIM_OFFSET -> raw.coerceIn(-360f, 360f)
            AnimatableProperty.SHAKE_AMPLITUDE -> raw.coerceIn(0f, 200f)
            AnimatableProperty.SHAKE_ROTATION -> raw.coerceIn(0f, 45f)
        }
    }

    private fun sanitizeEasing(x1: Float, y1: Float, x2: Float, y2: Float): CubicBezierEasing {
        fun clean(v: Float, fallback: Float): Float = if (v.isNaN() || v.isInfinite()) fallback else v
        return CubicBezierEasing(
            x1 = clean(x1, 0.42f).coerceIn(0f, 1f),
            y1 = clean(y1, 0f).coerceIn(-0.6f, 1.8f),
            x2 = clean(x2, 0.58f).coerceIn(0f, 1f),
            y2 = clean(y2, 1f).coerceIn(-0.6f, 1.8f)
        )
    }
}
