package com.example

import com.example.assistant.MotionAssistantContextBuilder
import com.example.assistant.MotionDraftValidator
import com.example.assistant.RawKeyframeDraft
import com.example.assistant.RawLayerDraftEdit
import com.example.assistant.RawMotionDraftSpec
import com.example.assistant.RawTrackDraft
import com.example.engine.AfterEffectsJsxExporter
import com.example.engine.ArabicTextEngine
import com.example.engine.AudioWaveformDecoder
import com.example.engine.BezierSolver
import com.example.engine.DeterministicNoise
import com.example.engine.ExportRenderer
import com.example.engine.Matrix2D
import com.example.engine.OffscreenEffectsEngine
import com.example.engine.SpatialPathEngine
import com.example.engine.StarterSceneFactory
import com.example.engine.TransformEngine
import com.example.engine.VoronoiShatter
import com.example.model.AnimatableProperty
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackConfig
import com.example.model.CubicBezierEasing
import com.example.model.CustomFontRepository
import com.example.model.EchoEffectConfig
import com.example.model.GlowEffectConfig
import com.example.model.Keyframe
import com.example.model.LayerBlendMode
import com.example.model.LayerType
import com.example.model.MaskConfig
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.ProjectRepository
import com.example.model.ShakeEffectConfig
import com.example.model.ShapeKind
import com.example.model.ShatterEffectConfig
import com.example.model.SliceEffectConfig
import com.example.model.StrokeLineCap
import com.example.model.TimelineMarker
import com.example.model.TrimPathConfig
import com.example.viewmodel.StudioViewModel
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionEngineUnitTest {

    @Test
    fun bezierSolver_handlesLinearAndOvershoot() {
        assertEquals(0.5f, BezierSolver.evaluate(0.5f, CubicBezierEasing.LINEAR), 1e-4f)
        val overshootVal = BezierSolver.evaluate(0.55f, CubicBezierEasing.OVERSHOOT)
        assertTrue("Expected overshoot > 1.0, got $overshootVal", overshootVal > 1.0f)
        assertEquals(0f, BezierSolver.evaluate(0f, CubicBezierEasing.OVERSHOOT), 1e-5f)
        assertEquals(1f, BezierSolver.evaluate(1f, CubicBezierEasing.OVERSHOOT), 1e-5f)
    }

    @Test
    fun pivotZeroJump_keepsVisualPointIdentical() {
        val layer = MotionLayer(
            id = "l1",
            name = "Test",
            type = LayerType.TEXT,
            x = 400f,
            y = 300f,
            anchorX = 10f,
            anchorY = -20f,
            scaleX = 140f,
            scaleY = 80f,
            rotation = 33f
        )
        val before = TransformEngine.evaluateLayer(layer, mapOf(layer.id to layer), 0f)
        val sampleLocalPoint = 50f to -35f
        val (wxBefore, wyBefore) = before.contentToWorld.mapPoint(sampleLocalPoint.first, sampleLocalPoint.second)

        val dAx = 45f
        val dAy = -28f
        val (compDx, compDy) = TransformEngine.computeAnchorMoveCompensation(
            deltaAnchorX = dAx,
            deltaAnchorY = dAy,
            localRotationDeg = layer.rotation,
            localScaleXPercent = layer.scaleX,
            localScaleYPercent = layer.scaleY
        )
        val moved = layer.copy(
            anchorX = layer.anchorX + dAx,
            anchorY = layer.anchorY + dAy,
            x = layer.x + compDx,
            y = layer.y + compDy
        )
        val after = TransformEngine.evaluateLayer(moved, mapOf(moved.id to moved), 0f)
        val (wxAfter, wyAfter) = after.contentToWorld.mapPoint(sampleLocalPoint.first, sampleLocalPoint.second)

        assertEquals(wxBefore, wxAfter, 1e-3f)
        assertEquals(wyBefore, wyAfter, 1e-3f)
    }

    @Test
    fun parentingWithFollowDelay_evaluatesParentAtDelayedFrame() {
        val parent = MotionLayer(
            id = "parent",
            name = "Parent",
            type = LayerType.NULL,
            tracks = mapOf(
                AnimatableProperty.POSITION_X to listOf(
                    Keyframe("k0", 0, 0f, CubicBezierEasing.LINEAR),
                    Keyframe("k1", 20, 200f, CubicBezierEasing.LINEAR)
                )
            )
        )
        val child = MotionLayer(
            id = "child",
            name = "Child",
            type = LayerType.TEXT,
            parentId = "parent",
            followDelayFrames = 5,
            x = 10f,
            y = 0f
        )
        val byId = mapOf(parent.id to parent, child.id to child)
        val eval = TransformEngine.evaluateLayer(child, byId, 15f)
        val (wx, _) = eval.pivotToWorld.mapPoint(0f, 0f)
        assertEquals(110f, wx, 1e-3f)
    }

    @Test
    fun spatialMotionPath_curvesAwayFromChordAndSamplesFrameSpeedDots() {
        val layer = MotionLayer(
            id = "curved",
            name = "Curved",
            type = LayerType.TEXT,
            tracks = mapOf(
                AnimatableProperty.POSITION_X to listOf(
                    Keyframe("px0", 0, 0f, CubicBezierEasing.LINEAR, spatialOutTangent = 0f),
                    Keyframe("px1", 20, 200f, CubicBezierEasing.LINEAR, spatialInTangent = 0f)
                ),
                AnimatableProperty.POSITION_Y to listOf(
                    Keyframe("py0", 0, 0f, CubicBezierEasing.LINEAR, spatialOutTangent = -160f),
                    Keyframe("py1", 20, 0f, CubicBezierEasing.LINEAR, spatialInTangent = -160f)
                )
            )
        )
        assertTrue(SpatialPathEngine.hasCurvedSpatialTangents(layer))
        val (midX, midY) = SpatialPathEngine.evaluatePosition(layer, 10f)
        assertEquals(100f, midX, 2f)
        assertTrue("Expected arc apex y < -100, got $midY", midY < -100f)

        val pathData = SpatialPathEngine.buildMotionPathData(layer)
        assertNotNull(pathData)
        assertEquals(19, pathData!!.frameSpeedDots.size)
    }

    @Test
    fun maskBoxKeyframes_evaluateCleanlyInTransformEngine() {
        val layer = MotionLayer(
            id = "masked",
            name = "Masked Text",
            type = LayerType.TEXT,
            mask = MaskConfig(mode = MaskMode.BOX_WIPE, width = 100f, feather = 0f),
            tracks = mapOf(
                AnimatableProperty.MASK_WIDTH to listOf(
                    Keyframe("mw0", 0, 100f, CubicBezierEasing.LINEAR),
                    Keyframe("mw1", 20, 500f, CubicBezierEasing.LINEAR)
                ),
                AnimatableProperty.MASK_FEATHER to listOf(
                    Keyframe("mf0", 0, 0f, CubicBezierEasing.LINEAR),
                    Keyframe("mf1", 20, 40f, CubicBezierEasing.LINEAR)
                )
            )
        )
        val eval = TransformEngine.evaluateLayer(layer, mapOf(layer.id to layer), 10f)
        assertEquals(300f, eval.maskWidth, 1e-3f)
        assertEquals(20f, eval.maskFeather, 1e-3f)
    }

    @Test
    fun waveformSparseBinInterpolation_fillsGapsSmoothly() {
        val raw = floatArrayOf(0.2f, 0f, 0f, 0.8f)
        val counts = intArrayOf(1, 0, 0, 1)
        val filled = AudioWaveformDecoder.interpolateSparseBins(raw, counts)
        assertEquals(0.4f, filled[1], 1e-4f)
        assertEquals(0.6f, filled[2], 1e-4f)
    }

    @Test
    fun arabicTextEngine_detectsArabicAndLocksTracking() {
        assertTrue(ArabicTextEngine.containsArabic("حركة وإبداع"))
        assertFalse(ArabicTextEngine.containsArabic("KINETIC MOTION"))
        assertEquals(0f, ArabicTextEngine.safeTrackingPx("حركة وإبداع", 14f), 1e-5f)
        assertEquals(14f, ArabicTextEngine.safeTrackingPx("KINETIC", 14f), 1e-5f)
    }

    @Test
    fun voronoiShatter_isDeterministicAndProducesValidPolygons() {
        val runA = VoronoiShatter.computeVoronoiShards(400f, 160f, 12, seed = 77)
        val runB = VoronoiShatter.computeVoronoiShards(400f, 160f, 12, seed = 77)
        assertEquals(12, runA.size)
        assertEquals(runA, runB)
        assertTrue(runA.all { it.polygon.size >= 3 })
    }

    @Test
    fun matrix2D_inversionRoundTrip() {
        val m = Matrix2D.trs(123f, -45f, 37f, 1.5f, 0.75f)
        val inv = m.invert()!!
        val (x, y) = (inv * m).mapPoint(42f, -19f)
        assertEquals(42f, x, 1e-3f)
        assertEquals(-19f, y, 1e-3f)
    }

    @Test
    fun premultipliedMotionBlur_preservesCrispAlphaWithoutDarkHalo() {
        val pixelCount = 2
        val accR = IntArray(pixelCount)
        val accG = IntArray(pixelCount)
        val accB = IntArray(pixelCount)
        val accA = IntArray(pixelCount)
        val out = IntArray(pixelCount)

        // 4 sub-frames: pixel 0 is opaque white for 2 samples & transparent for 2 samples;
        // pixel 1 is opaque amber (#F59E0B) for 1 sample & transparent for 3 samples.
        val sample0 = intArrayOf(0xFFFFFFFF.toInt(), 0xFFF59E0B.toInt())
        val sample1 = intArrayOf(0xFFFFFFFF.toInt(), 0x00000000)
        val sample2 = intArrayOf(0x00000000, 0x00000000)
        val sample3 = intArrayOf(0x00000000, 0x00000000)

        listOf(sample0, sample1, sample2, sample3).forEach { sub ->
            ExportRenderer.accumulatePremultipliedSubFrame(sub, pixelCount, accR, accG, accB, accA)
        }
        ExportRenderer.resolvePremultipliedPixels(4, pixelCount, accR, accG, accB, accA, out)

        // Pixel 0: alpha ~127, RGB MUST remain pure white (255, 255, 255) with zero dark halo
        assertEquals(127, (out[0] ushr 24) and 0xFF)
        assertEquals(255, (out[0] ushr 16) and 0xFF)
        assertEquals(255, (out[0] ushr 8) and 0xFF)
        assertEquals(255, out[0] and 0xFF)

        // Pixel 1: alpha ~63, RGB MUST remain pure amber (245, 158, 11) with zero darkening
        assertEquals(63, (out[1] ushr 24) and 0xFF)
        assertEquals(0xF5, (out[1] ushr 16) and 0xFF)
        assertEquals(0x9E, (out[1] ushr 8) and 0xFF)
        assertEquals(0x0B, out[1] and 0xFF)
    }

    @Test
    fun afterEffectsJsx_strictEs3ComplianceAndFeatures() {
        val base = StarterSceneFactory.createDefaultProject()
        val matteLayer = base.layers.first { it.type == LayerType.SHAPE }
        val enrichedLayers = base.layers.map { l ->
            when (l.id) {
                "layer_arabic_title" -> l.copy(
                    sliceEffect = SliceEffectConfig(enabled = true, splitDistance = 32f, cutAngleDeg = 18f),
                    mask = MaskConfig(mode = MaskMode.BOX_WIPE, x = 0f, y = 0f, width = 620f, height = 180f, feather = 12f)
                )
                "layer_bilingual_sub" -> l.copy(
                    shatterEffect = ShatterEffectConfig(enabled = true, progress = 45f, forceStrength = 260f),
                    mask = MaskConfig(mode = MaskMode.ALPHA_MATTE, trackMatteLayerId = matteLayer.id)
                )
                else -> l
            }
        }
        val project = base.copy(
            layers = enrichedLayers,
            markers = base.markers + TimelineMarker("mk_test", 24, "Drop Hit", "#22D3EE")
        )
        val snapshotBefore = project.copy()

        val jsx = AfterEffectsJsxExporter.generateExtendScript(project)

        // Strictly read-only on StudioProject
        assertEquals(snapshotBefore, project)

        // Strict ES3 compliance audit (strip string literals / comments before checking ES6 keywords)
        val codeOnly = jsx
            .replace(Regex("//.*"), "")
            .replace(Regex("\"(?:\\\\.|[^\"\\\\])*\""), "\"\"")
        assertFalse("ES6 'let' found in AE ExtendScript", Regex("\\blet\\s+").containsMatchIn(codeOnly))
        assertFalse("ES6 'const' found in AE ExtendScript", Regex("\\bconst\\s+").containsMatchIn(codeOnly))
        assertFalse("ES6 arrow function '=>' found in AE ExtendScript", codeOnly.contains("=>"))
        assertFalse("ES6 template literal backtick found in AE ExtendScript", codeOnly.contains("`"))

        // Core AE feature verification
        assertTrue(jsx.contains("app.beginUndoGroup(\"Import FrameCut\")"))
        assertTrue(jsx.contains("app.endUndoGroup()"))
        assertTrue("Arabic RTL text must be preserved verbatim", jsx.contains("حركة وإبداع بلا حدود"))
        assertTrue("Follow Delay valueAtTime expression expected", jsx.contains("valueAtTime(t)"))
        assertTrue("Track matte modern API expected", jsx.contains("setTrackMatte"))
        assertTrue("Track matte legacy fallback expected", jsx.contains("trackMatteType"))
        assertTrue("Spatial Bezier tangent API expected", jsx.contains("setSpatialTangentsAtKey"))
        assertTrue("Dimension-matched KeyframeEase expected", jsx.contains("new KeyframeEase("))
        assertTrue("Slice effect mapping expected", jsx.contains("ADBE Linear Wipe"))
        assertTrue("Shatter effect mapping expected", jsx.contains("ADBE Shatter"))
        assertTrue("Slider Control fallback expected", jsx.contains("ADBE Slider Control"))
        assertTrue("Composition markers expected", jsx.contains("new MarkerValue("))
    }

    @Test
    fun assistantContextBuilder_excludesAudioBytesAndIncludesMarkersAndLayers() {
        val base = StarterSceneFactory.createDefaultProject()
        val project = base.copy(
            audioTrack = AudioTrackConfig(
                uriString = "content://secret.provider/private_audio_track.mp3",
                displayName = "private_audio_track.mp3",
                durationMs = 12_000L,
                peaks = listOf(0.123f, 0.987f, 0.456f)
            ),
            markers = listOf(TimelineMarker("mk1", 18, "Kick Hit", "#22D3EE"))
        )

        val ctxJson = MotionAssistantContextBuilder.buildContextJson(
            project = project,
            currentFrame = 12,
            selectedLayerId = "layer_arabic_title"
        )

        // Must include lightweight metadata, layer text, and marker frame timestamps
        assertTrue(ctxJson.contains("\"aspectRatio\":\"16:9\""))
        assertTrue(ctxJson.contains("\"fps\":30"))
        assertTrue(ctxJson.contains("\"durationFrames\":150"))
        assertTrue(ctxJson.contains("حركة وإبداع بلا حدود"))
        assertTrue(ctxJson.contains("\"frame\":18"))
        assertTrue(ctxJson.contains("Kick Hit"))

        // Must NEVER include audio URIs, filenames, or raw waveform peaks/bytes
        assertFalse(ctxJson.contains("private_audio_track.mp3"))
        assertFalse(ctxJson.contains("content://secret.provider"))
        assertFalse(ctxJson.contains("0.987"))
    }

    @Test
    fun motionDraftValidator_blocksLockedLayersProtectsArabicTrackingAndPreservesAudioAndMarkers() {
        val base = StarterSceneFactory.createDefaultProject()
        val audio = AudioTrackConfig(
            uriString = "content://audio/track.wav",
            displayName = "track.wav",
            durationMs = 8000L,
            peaks = listOf(0.5f, 0.8f)
        )
        val markers = listOf(TimelineMarker("mk_beat_1", 20, "Beat 1", "#22D3EE"))
        val lockedSubtitle = base.layers.map { l ->
            if (l.id == "layer_bilingual_sub") l.copy(locked = true) else l
        }
        val project = base.copy(layers = lockedSubtitle, audioTrack = audio, markers = markers)

        val rawSpec = RawMotionDraftSpec(
            summary = "Sync title and attempt locked subtitle + invalid tracking",
            layerEdits = listOf(
                RawLayerDraftEdit(
                    layerId = "layer_bilingual_sub", // LOCKED — must be skipped!
                    rationale = "Should be blocked",
                    followDelayFrames = 10,
                    enableSlice = true,
                    sliceCutAngleDeg = 15f,
                    enableShatter = false,
                    tracks = listOf(
                        RawTrackDraft("OPACITY", listOf(RawKeyframeDraft(0, 0f, 0.2f, 0f, 0.8f, 1f)))
                    )
                ),
                RawLayerDraftEdit(
                    layerId = "layer_arabic_title",
                    rationale = "Smooth opacity + clamped easing, blocked Arabic tracking",
                    followDelayFrames = 95, // must clamp to 60
                    enableSlice = true,
                    sliceCutAngleDeg = 22f,
                    enableShatter = null,
                    tracks = listOf(
                        RawTrackDraft(
                            "TRACKING", // Arabic text — must be stripped!
                            listOf(RawKeyframeDraft(0, 20f, 0.2f, 0f, 0.8f, 1f))
                        ),
                        RawTrackDraft(
                            "OPACITY",
                            listOf(
                                RawKeyframeDraft(-5, -20f, -0.5f, -2.0f, 1.5f, 5.0f), // out of bounds -> clamped
                                RawKeyframeDraft(20, 150f, 0.16f, 1.0f, 0.30f, 1.0f)
                            )
                        )
                    )
                )
            )
        )

        val validated = MotionDraftValidator.validateDraftSpec(rawSpec, project).getOrThrow()
        assertEquals(1, validated.layerEdits.size)
        assertEquals(listOf("Bilingual Subtitle"), validated.skippedLockedLayers)

        val titleEdit = validated.layerEdits.first()
        assertEquals("layer_arabic_title", titleEdit.layerId)
        assertEquals(60, titleEdit.followDelayFrames)
        assertFalse("Arabic tracking track must be blocked", titleEdit.tracks.containsKey(AnimatableProperty.TRACKING))

        val opKfs = titleEdit.tracks[AnimatableProperty.OPACITY]!!
        assertEquals(2, opKfs.size)
        assertEquals(0, opKfs[0].frame)
        assertEquals(0f, opKfs[0].value, 1e-4f)
        assertEquals(0f, opKfs[0].easingOut.x1, 1e-4f)
        assertEquals(-0.6f, opKfs[0].easingOut.y1, 1e-4f)
        assertEquals(1f, opKfs[0].easingOut.x2, 1e-4f)
        assertEquals(1.8f, opKfs[0].easingOut.y2, 1e-4f)
        assertEquals(20, opKfs[1].frame)
        assertEquals(100f, opKfs[1].value, 1e-4f)

        val applied = MotionDraftValidator.applyValidatedDraft(project, validated)
        // Audio track, beat markers, and locked layer must remain untouched
        assertEquals(audio, applied.audioTrack)
        assertEquals(markers, applied.markers)
        assertEquals(
            project.layers.first { it.id == "layer_bilingual_sub" },
            applied.layers.first { it.id == "layer_bilingual_sub" }
        )
        val appliedTitle = applied.layers.first { it.id == "layer_arabic_title" }
        assertTrue(appliedTitle.sliceEffect.enabled)
        assertEquals(22f, appliedTitle.sliceEffect.cutAngleDeg, 1e-4f)
        assertEquals(60, appliedTitle.followDelayFrames)
        assertEquals(2, appliedTitle.tracks[AnimatableProperty.OPACITY]?.size)
    }

    @Test
    fun projectRepository_confinesPathsAndRejectsTraversal() {
        val tempRoot = File(System.getProperty("java.io.tmpdir"), "framecut_test_projects")
        tempRoot.mkdirs()

        val valid = ProjectRepository.resolveConfinedProjectFile(tempRoot, "proj_alpha_01")
        assertTrue(valid.canonicalPath.startsWith(tempRoot.canonicalPath))
        assertTrue(valid.name == "proj_alpha_01.framecut")

        // Legacy .kinegraph extension remains seamlessly supported for reading/migration
        val legacy = ProjectRepository.resolveConfinedProjectFile(tempRoot, "proj_alpha_01", ProjectRepository.LEGACY_FILE_EXT)
        assertEquals("proj_alpha_01.kinegraph", legacy.name)
        assertTrue(ProjectRepository.isSupportedProjectFileName("demo.framecut"))
        assertTrue(ProjectRepository.isSupportedProjectFileName("demo.kinegraph"))
        assertFalse(ProjectRepository.isSupportedProjectFileName("demo.txt"))
        assertEquals("demo", ProjectRepository.stripProjectExtension("demo.framecut"))
        assertEquals("demo", ProjectRepository.stripProjectExtension("demo.kinegraph"))

        var rejectedTraversal = false
        try {
            ProjectRepository.resolveConfinedProjectFile(tempRoot, "../escape")
        } catch (_: IllegalArgumentException) {
            rejectedTraversal = true
        }
        assertTrue("Path traversal ID must be rejected", rejectedTraversal)

        val blank = ProjectRepository.createBlankProject("Promo Reel", AspectRatioPreset.RATIO_9_16, 60, 300)
        assertEquals("Promo Reel", blank.name)
        assertEquals(AspectRatioPreset.RATIO_9_16, blank.composition.aspectRatio)
        assertEquals(60, blank.composition.fps)
        assertEquals(300, blank.composition.durationFrames)
        assertEquals(1, blank.layers.size)

        val defaultNamed = ProjectRepository.createBlankProject("", AspectRatioPreset.RATIO_16_9, 30, 150)
        assertEquals("FrameCut Project", defaultNamed.name)
    }

    @Test
    fun undoRedoHistory_supportsFull50StepStack() {
        val vm = StudioViewModel()
        // Perform 55 distinct edits; stack must retain exactly 50 undo steps
        for (i in 1..55) {
            vm.setDurationFrames(60 + i)
        }
        assertEquals(StudioViewModel.MAX_UNDO_STEPS, vm.uiState.value.undoDepth)
        assertTrue(vm.uiState.value.canUndo)

        // Undo 50 times cleanly and verify redo tracks all 50 steps
        repeat(50) { vm.undo() }
        assertEquals(0, vm.uiState.value.undoDepth)
        assertFalse(vm.uiState.value.canUndo)
        assertEquals(50, vm.uiState.value.redoDepth)
        assertTrue(vm.uiState.value.canRedo)

        // Redo back to final state
        repeat(50) { vm.redo() }
        assertEquals(115, vm.uiState.value.project.composition.durationFrames)
        assertEquals(50, vm.uiState.value.undoDepth)
        assertEquals(0, vm.uiState.value.redoDepth)
    }

    @Test
    fun cinematicFx_deterministicShakeIsReproducibleSmoothAndCascadesToChildren() {
        val a = DeterministicNoise.evaluateShake(
            frame = 17.5f,
            fps = 30,
            amplitudePx = 28f,
            frequencyHz = 9f,
            rotationDeg = 6f,
            seed = 42
        )
        val b = DeterministicNoise.evaluateShake(
            frame = 17.5f,
            fps = 30,
            amplitudePx = 28f,
            frequencyHz = 9f,
            rotationDeg = 6f,
            seed = 42
        )
        assertEquals(a, b)

        // Different seed produces different deterministic offset
        val diffSeed = DeterministicNoise.evaluateShake(
            frame = 17.5f,
            fps = 30,
            amplitudePx = 28f,
            frequencyHz = 9f,
            rotationDeg = 6f,
            seed = 99
        )
        assertNotEquals(a, diffSeed)

        // Smooth continuity across sub-frame Motion Blur samples
        val nearby = DeterministicNoise.evaluateShake(
            frame = 17.6f,
            fps = 30,
            amplitudePx = 28f,
            frequencyHz = 9f,
            rotationDeg = 6f,
            seed = 42
        )
        assertTrue("Sub-frame X delta should be smooth", abs(nearby.dx - a.dx) < 8f)
        assertTrue("Sub-frame Y delta should be smooth", abs(nearby.dy - a.dy) < 8f)

        // Zero amplitude yields zero translation
        val zeroAmp = DeterministicNoise.evaluateShake(12f, 30, 0f, 10f, 0f, 42)
        assertEquals(0f, zeroAmp.dx, 1e-6f)
        assertEquals(0f, zeroAmp.dy, 1e-6f)
        assertEquals(0f, zeroAmp.dRotDeg, 1e-6f)

        // Camera Null shake cascades to parented child layer via pivotToWorld
        val camNull = MotionLayer(
            id = "cam_null",
            name = "Camera Null",
            type = LayerType.NULL,
            x = 640f,
            y = 360f,
            shakeEffect = ShakeEffectConfig(enabled = true, amplitude = 30f, frequency = 11f, rotation = 4f, seed = 77)
        )
        val child = MotionLayer(
            id = "child_title",
            name = "Child",
            type = LayerType.TEXT,
            parentId = "cam_null",
            x = 0f,
            y = 0f
        )
        val evals = TransformEngine.evaluateAll(listOf(camNull, child), frame = 14.25f, fps = 30)
        val camEval = evals["cam_null"]!!
        val childEval = evals["child_title"]!!
        val (worldX, worldY) = childEval.contentToWorld.mapPoint(0f, 0f)
        assertEquals(640f + camEval.shakeDx, worldX, 1e-3f)
        assertEquals(360f + camEval.shakeDy, worldY, 1e-3f)
    }

    @Test
    fun cinematicFx_trimPathSegmentsWrapAroundAccurately() {
        val full = OffscreenEffectsEngine.computeTrimSegments(0f, 100f, 0f)
        assertEquals(1, full.size)
        assertEquals(0f, full[0].first, 1e-4f)
        assertEquals(1f, full[0].second, 1e-4f)

        val mid = OffscreenEffectsEngine.computeTrimSegments(25f, 75f, 0f)
        assertEquals(1, mid.size)
        assertEquals(0.25f, mid[0].first, 1e-4f)
        assertEquals(0.75f, mid[0].second, 1e-4f)

        // Wrap-around across 100% seam: 0..40% shifted by 270° (+0.75) -> [0.75..1.0] & [0.0..0.15]
        val wrapped = OffscreenEffectsEngine.computeTrimSegments(0f, 40f, 270f)
        assertEquals(2, wrapped.size)
        assertEquals(0.75f, wrapped[0].first, 1e-4f)
        assertEquals(1.0f, wrapped[0].second, 1e-4f)
        assertEquals(0.0f, wrapped[1].first, 1e-4f)
        assertEquals(0.15f, wrapped[1].second, 1e-4f)

        val empty = OffscreenEffectsEngine.computeTrimSegments(50f, 50f, 90f)
        assertTrue(empty.isEmpty())
    }

    @Test
    fun cinematicFx_modelDefaultsAndAfterEffectsJsxExportsAllProFxAsStrictEs3() {
        val defaultLayer = MotionLayer(id = "def", name = "Default", type = LayerType.SHAPE)
        assertEquals(LayerBlendMode.NORMAL, defaultLayer.blendMode)
        assertTrue(defaultLayer.fillEnabled)
        assertEquals(StrokeLineCap.ROUND, defaultLayer.strokeLineCap)
        assertFalse(defaultLayer.glowEffect.enabled)
        assertFalse(defaultLayer.trimPath.enabled)
        assertFalse(defaultLayer.echoEffect.enabled)
        assertFalse(defaultLayer.shakeEffect.enabled)

        val base = StarterSceneFactory.createDefaultProject()
        val updatedLayers = base.layers.map { layer ->
            when (layer.id) {
                "layer_cam_null" -> layer.copy(
                    shakeEffect = ShakeEffectConfig(enabled = true, amplitude = 18f, frequency = 10f, rotation = 3f, seed = 88),
                    tracks = layer.tracks + (
                        AnimatableProperty.SHAKE_AMPLITUDE to listOf(
                            Keyframe("kf_shk_0", 20, 26f, CubicBezierEasing.SHARP_EXPO_OUT),
                            Keyframe("kf_shk_1", 36, 0f, CubicBezierEasing.EASY_EASE)
                        )
                    )
                )
                "layer_accent_bar" -> layer.copy(
                    blendMode = LayerBlendMode.SCREEN,
                    fillEnabled = false,
                    strokeWidth = 6f,
                    strokeLineCap = StrokeLineCap.SQUARE,
                    trimPath = TrimPathConfig(enabled = true, start = 0f, end = 100f, offset = 0f),
                    tracks = layer.tracks + (
                        AnimatableProperty.TRIM_END to listOf(
                            Keyframe("kf_trm_0", 0, 0f, CubicBezierEasing.SHARP_EXPO_OUT),
                            Keyframe("kf_trm_1", 30, 100f, CubicBezierEasing.EASY_EASE)
                        )
                    )
                )
                "layer_arabic_title" -> layer.copy(
                    blendMode = LayerBlendMode.ADD,
                    glowEffect = GlowEffectConfig(
                        enabled = true,
                        intensity = 140f,
                        radius = 28f,
                        useLayerColor = false,
                        colorHex = "#F59E0B"
                    ),
                    echoEffect = EchoEffectConfig(
                        enabled = true,
                        copies = 4,
                        delayFrames = 1.5f,
                        decay = 0.6f,
                        useTint = true,
                        tintColorHex = "#22D3EE"
                    ),
                    tracks = layer.tracks + (
                        AnimatableProperty.GLOW_INTENSITY to listOf(
                            Keyframe("kf_glw_0", 0, 40f, CubicBezierEasing.EASY_EASE),
                            Keyframe("kf_glw_1", 34, 160f, CubicBezierEasing.SHARP_EXPO_OUT)
                        )
                    )
                )
                else -> layer.copy(blendMode = LayerBlendMode.OVERLAY)
            }
        }
        val project = base.copy(layers = updatedLayers)
        val jsx = AfterEffectsJsxExporter.generateExtendScript(project)

        // Strict ES3 compliance audit
        val codeOnly = jsx
            .replace(Regex("//.*"), "")
            .replace(Regex("\"(?:\\\\.|[^\"\\\\])*\""), "\"\"")
        assertFalse("ES6 'let' found in AE ExtendScript", Regex("\\blet\\s+").containsMatchIn(codeOnly))
        assertFalse("ES6 'const' found in AE ExtendScript", Regex("\\bconst\\s+").containsMatchIn(codeOnly))
        assertFalse("ES6 arrow function '=>' found in AE ExtendScript", codeOnly.contains("=>"))
        assertFalse("ES6 template literal backtick found in AE ExtendScript", codeOnly.contains("`"))

        // Verify all 5 Cinematic Pro FX mappings in AE ExtendScript
        assertTrue(jsx.contains("BlendingMode.ADD"))
        assertTrue(jsx.contains("BlendingMode.SCREEN"))
        assertTrue(jsx.contains("BlendingMode.OVERLAY"))
        assertTrue(jsx.contains("ADBE Vector Filter - Trim"))
        assertTrue(jsx.contains("ADBE Vector Trim End"))
        assertTrue(jsx.contains("ADBE Vector Stroke Line Cap"))
        assertTrue(jsx.contains("ADBE Glo2"))
        assertTrue(jsx.contains("ADBE Glo2-0002"))
        assertTrue(jsx.contains("ADBE Glo2-0003"))
        assertTrue(jsx.contains("ADBE Echo"))
        assertTrue(jsx.contains("ADBE Echo-0001"))
        assertTrue(jsx.contains("FrameCut Shake Amp"))
        assertTrue(jsx.contains("seedRandom(88, true)"))
        assertTrue(jsx.contains("wiggle("))
    }

    @Test
    fun customFontRepository_validatesHeadersDisplayNamesAndConfinement() {
        assertTrue(CustomFontRepository.isSupportedFontExtension("IBM_Plex_Sans_Arabic-Bold.ttf"))
        assertTrue(CustomFontRepository.isSupportedFontExtension("GE_SS_Two.OTF"))
        assertFalse(CustomFontRepository.isSupportedFontExtension("notes.txt"))

        assertEquals(
            "ttf",
            CustomFontRepository.detectFontExtensionFromHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00))
        )
        assertEquals(
            "otf",
            CustomFontRepository.detectFontExtensionFromHeader(byteArrayOf(0x4F, 0x54, 0x54, 0x4F))
        )
        assertEquals(
            null,
            CustomFontRepository.detectFontExtensionFromHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        )

        assertEquals(
            "IBM Plex Sans Arabic Bold",
            CustomFontRepository.extractFontFamilyDisplayName("IBM_Plex_Sans_Arabic-Bold.ttf")
        )
        assertEquals(
            "Custom Font",
            CustomFontRepository.extractFontFamilyDisplayName(".ttf")
        )

        val fontsDir = File(System.getProperty("java.io.tmpdir"), "framecut_test_fonts")
        fontsDir.mkdirs()
        val okFile = CustomFontRepository.resolveConfinedFontFile(fontsDir, "cfont_abc123.ttf")
        assertTrue(okFile.canonicalPath.startsWith(fontsDir.canonicalPath))

        var rejected = false
        try {
            CustomFontRepository.resolveConfinedFontFile(fontsDir, "../evil.ttf")
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("Font path traversal must be rejected", rejected)
    }

    @Test
    fun afterEffectsJsx_emitsCustomImportedFontFamilyAndFallsBackToBundled() {
        val base = StarterSceneFactory.createDefaultProject()
        val updated = base.copy(
            layers = base.layers.map { l ->
                if (l.id == "layer_arabic_title") {
                    l.copy(customFontId = "cfont_12345", customFontName = "IBM Plex Sans Arabic Bold")
                } else l
            }
        )
        val jsxCustom = AfterEffectsJsxExporter.generateExtendScript(updated)
        assertTrue(
            "Expected custom imported font family name in AE textDoc.font",
            jsxCustom.contains("textDoc.font = \"IBM Plex Sans Arabic Bold\";")
        )
        assertTrue(jsxCustom.contains("// Generated by FrameCut Motion Graphics Studio"))

        val jsxFallback = AfterEffectsJsxExporter.generateExtendScript(base)
        assertTrue(
            "Expected bundled Cairo-Bold fallback when no custom font is set",
            jsxFallback.contains("textDoc.font = \"Cairo-Bold\";")
        )
    }
}
