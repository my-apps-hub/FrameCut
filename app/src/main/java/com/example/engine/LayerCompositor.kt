package com.example.engine

import android.content.Context
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.os.Build
import com.example.model.LayerBlendMode
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.StudioProject
import kotlin.math.pow

/**
 * Single-source-of-truth layer compositor shared by Live Stage Preview,
 * Offline PNG Sequence (+ Motion Blur) Export, and MP4 Preview Export.
 *
 * Guarantees pixel-identical rendering of Layer Blend Modes, Cinematic Glow,
 * Vector Trim Paths, Deterministic Echo Trails, Deterministic Shake, Masks & Track Mattes.
 */
object LayerCompositor {

    fun buildBlendModePaint(mode: LayerBlendMode): Paint? {
        if (mode == LayerBlendMode.NORMAL) return null
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                blendMode = when (mode) {
                    LayerBlendMode.NORMAL -> BlendMode.SRC_OVER
                    LayerBlendMode.ADD -> BlendMode.PLUS
                    LayerBlendMode.SCREEN -> BlendMode.SCREEN
                    LayerBlendMode.MULTIPLY -> BlendMode.MULTIPLY
                    LayerBlendMode.OVERLAY -> BlendMode.OVERLAY
                }
            } else {
                xfermode = PorterDuffXfermode(
                    when (mode) {
                        LayerBlendMode.NORMAL -> PorterDuff.Mode.SRC_OVER
                        LayerBlendMode.ADD -> PorterDuff.Mode.ADD
                        LayerBlendMode.SCREEN -> PorterDuff.Mode.SCREEN
                        LayerBlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
                        LayerBlendMode.OVERLAY -> PorterDuff.Mode.OVERLAY
                    }
                )
            }
        }
    }

    /**
     * Renders all visible composition layers bottom-to-top onto [canvas] inside [boundsRect].
     * [applyCompTransform] maps composition coordinates `(0..compW, 0..compH)` into canvas space.
     */
    fun renderCompositionLayers(
        context: Context,
        canvas: Canvas,
        project: StudioProject,
        compFrame: Float,
        boundsRect: RectF,
        preEvaluatedMap: Map<String, EvaluatedLayerState>? = null,
        applyCompTransform: (Canvas) -> Unit
    ) {
        val fps = project.composition.fps.coerceAtLeast(1)
        val layersById = project.layers.associateBy { it.id }
        val evaluatedMap = preEvaluatedMap ?: TransformEngine.evaluateAll(project.layers, compFrame, fps = fps)

        val activeMatteSources = project.layers.mapNotNull { layer ->
            val m = layer.mask
            if (layer.visible && (m.mode == MaskMode.ALPHA_MATTE || m.mode == MaskMode.ALPHA_INVERTED_MATTE)) {
                m.trackMatteLayerId
            } else null
        }.toSet()

        for (layer in project.layers) {
            if (!layer.visible || layer.type == LayerType.NULL) continue
            if (layer.id in activeMatteSources) continue
            val currentEval = evaluatedMap[layer.id] ?: continue

            val blendPaint = buildBlendModePaint(layer.blendMode)
            val blendSaveCount = if (blendPaint != null) {
                canvas.saveLayer(boundsRect, blendPaint)
            } else {
                -1
            }

            // 1. Deterministic Echo / Motion Trails (rendered back-to-front before current frame)
            val echo = layer.echoEffect
            if (echo.enabled && echo.copies > 0) {
                val safeCopies = echo.copies.coerceIn(1, 10)
                val safeDelay = echo.delayFrames.coerceIn(0.5f, 10f)
                val safeDecay = echo.decay.coerceIn(0.1f, 0.95f)
                val echoTint = if (echo.useTint) {
                    OffscreenEffectsEngine.parseColorSafe(echo.tintColorHex, Color.parseColor("#22D3EE"))
                } else null

                for (i in safeCopies downTo 1) {
                    val echoFrame = compFrame - (i * safeDelay)
                    if (echoFrame < 0f) continue
                    val opacityFactor = safeDecay.toDouble().pow(i.toDouble()).toFloat().coerceIn(0f, 1f)
                    if (opacityFactor <= 0.005f) continue

                    val echoEval = TransformEngine.evaluateLayer(
                        layer = layer,
                        allLayersById = layersById,
                        frame = echoFrame,
                        fps = fps
                    )
                    val echoMatteEval = resolveTrackMatteEval(
                        layer = layer,
                        layersById = layersById,
                        frame = echoFrame,
                        fps = fps,
                        cachedMap = null
                    )
                    renderSingleLayerPass(
                        context = context,
                        canvas = canvas,
                        ev = echoEval,
                        matteSourceEval = echoMatteEval,
                        boundsRect = boundsRect,
                        opacityScale = opacityFactor,
                        tintColorInt = echoTint,
                        applyCompTransform = applyCompTransform
                    )
                }
            }

            // 2. Primary Current-Frame Layer Pass
            val primaryMatteEval = resolveTrackMatteEval(
                layer = layer,
                layersById = layersById,
                frame = compFrame,
                fps = fps,
                cachedMap = evaluatedMap
            )
            renderSingleLayerPass(
                context = context,
                canvas = canvas,
                ev = currentEval,
                matteSourceEval = primaryMatteEval,
                boundsRect = boundsRect,
                opacityScale = 1f,
                tintColorInt = null,
                applyCompTransform = applyCompTransform
            )

            if (blendSaveCount >= 0) {
                canvas.restoreToCount(blendSaveCount)
            }
        }
    }

    private fun resolveTrackMatteEval(
        layer: MotionLayer,
        layersById: Map<String, MotionLayer>,
        frame: Float,
        fps: Int,
        cachedMap: Map<String, EvaluatedLayerState>?
    ): EvaluatedLayerState? {
        val maskCfg = layer.mask
        if (maskCfg.mode != MaskMode.ALPHA_MATTE && maskCfg.mode != MaskMode.ALPHA_INVERTED_MATTE) {
            return null
        }
        val matteLayer = maskCfg.trackMatteLayerId?.let { layersById[it] }?.takeIf { it.type == LayerType.SHAPE }
            ?: return null
        return cachedMap?.get(matteLayer.id)
            ?: TransformEngine.evaluateLayer(matteLayer, layersById, frame, fps = fps)
    }

    private fun renderSingleLayerPass(
        context: Context,
        canvas: Canvas,
        ev: EvaluatedLayerState,
        matteSourceEval: EvaluatedLayerState?,
        boundsRect: RectF,
        opacityScale: Float,
        tintColorInt: Int?,
        applyCompTransform: (Canvas) -> Unit
    ) {
        val layer = ev.layer
        val maskCfg = layer.mask
        val isBoxMask = maskCfg.mode == MaskMode.BOX_WIPE

        if (!isBoxMask && matteSourceEval == null) {
            canvas.save()
            applyCompTransform(canvas)
            canvas.concat(ev.contentToWorld.toAndroidMatrix())
            OffscreenEffectsEngine.drawLayerContent(
                context = context,
                canvas = canvas,
                state = ev,
                opacityScale = opacityScale,
                tintColorInt = tintColorInt
            )
            canvas.restore()
            return
        }

        val outerSave = canvas.saveLayer(boundsRect, null)
        canvas.save()
        applyCompTransform(canvas)
        canvas.concat(ev.contentToWorld.toAndroidMatrix())
        OffscreenEffectsEngine.drawLayerContent(
            context = context,
            canvas = canvas,
            state = ev,
            opacityScale = opacityScale,
            tintColorInt = tintColorInt
        )
        canvas.restore()

        val isInverted = if (isBoxMask) {
            maskCfg.invert
        } else {
            maskCfg.mode == MaskMode.ALPHA_INVERTED_MATTE
        }
        val xferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(
                if (isInverted) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN
            )
        }
        val maskSave = canvas.saveLayer(boundsRect, xferPaint)

        if (isBoxMask) {
            val maskToWorld = ev.parentToWorld *
                Matrix2D.translate(ev.maskX, ev.maskY) *
                Matrix2D.rotateDeg(ev.maskRotation)
            canvas.save()
            applyCompTransform(canvas)
            canvas.concat(maskToWorld.toAndroidMatrix())
            val maskFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
                if (ev.maskFeather > 0.5f) {
                    maskFilter = BlurMaskFilter(ev.maskFeather, BlurMaskFilter.Blur.NORMAL)
                }
            }
            canvas.drawRect(
                -ev.maskWidth * 0.5f,
                -ev.maskHeight * 0.5f,
                ev.maskWidth * 0.5f,
                ev.maskHeight * 0.5f,
                maskFill
            )
            canvas.restore()
        } else if (matteSourceEval != null) {
            canvas.save()
            applyCompTransform(canvas)
            canvas.concat(matteSourceEval.contentToWorld.toAndroidMatrix())
            OffscreenEffectsEngine.drawLayerContent(context, canvas, matteSourceEval)
            canvas.restore()
        }

        canvas.restoreToCount(maskSave)
        canvas.restoreToCount(outerSave)
    }
}
