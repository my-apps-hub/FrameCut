package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import com.example.model.LayerType
import com.example.model.MotionLayer
import com.example.model.ShapeKind
import com.example.model.StrokeLineCap
import com.example.model.StudioFont
import com.example.model.TextAlignMode
import com.example.model.TextDirectionMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class OffscreenLayerBitmap(
    val bitmap: Bitmap,
    val contentWidth: Float,
    val contentHeight: Float,
    val padX: Float,
    val padY: Float
)

data class GlowLayerBitmap(
    val bitmap: Bitmap,
    /** World/local space width this downsampled glow bitmap spans when drawn centered at (0,0). */
    val spanWidth: Float,
    /** World/local space height this downsampled glow bitmap spans when drawn centered at (0,0). */
    val spanHeight: Float
)

/**
 * Renders connected Arabic/English text and shapes (including Stroke controls & PathMeasure Trim Paths)
 * onto generously padded offscreen Bitmaps, and applies deterministic Glow/Bloom, Slice/Cut, and
 * Voronoi Shatter effects identically across Live Stage, PNG Sequence + Motion Blur, and MP4 export.
 */
object OffscreenEffectsEngine {

    private data class BitmapCacheKey(
        val layerType: LayerType,
        val text: String,
        val font: StudioFont,
        val customFontId: String?,
        val fontSize: Int,
        val bold: Boolean,
        val textColor: String,
        val direction: TextDirectionMode,
        val align: TextAlignMode,
        val trackingKey: Int,
        val lineHeightKey: Int,
        val shapeKind: ShapeKind,
        val shapeW: Int,
        val shapeH: Int,
        val fillEnabled: Boolean,
        val fillColor: String,
        val strokeColor: String,
        val strokeWidth: Int,
        val strokeLineCap: StrokeLineCap,
        val cornerRadius: Int,
        val trimEnabled: Boolean,
        val trimStartKey: Int,
        val trimEndKey: Int,
        val trimOffsetKey: Int
    )

    private data class GlowCacheKey(
        val baseKey: BitmapCacheKey,
        val radiusKey: Int,
        val useLayerColor: Boolean,
        val glowColorHex: String
    )

    private val bitmapCache = LinkedHashMap<BitmapCacheKey, OffscreenLayerBitmap>(24, 0.75f, true)
    private val glowCache = LinkedHashMap<GlowCacheKey, GlowLayerBitmap>(16, 0.75f, true)

    fun parseColorSafe(hex: String, fallback: Int = Color.WHITE): Int {
        return runCatching {
            val cleaned = hex.trim()
            Color.parseColor(if (cleaned.startsWith("#")) cleaned else "#$cleaned")
        }.getOrDefault(fallback)
    }

    /**
     * Pure-Kotlin normalized [0..1] Trim Path interval solver with wrap-around offset.
     * Matches Adobe After Effects `ADBE Vector Filter - Trim` semantics.
     */
    fun computeTrimSegments(
        trimStartPct: Float,
        trimEndPct: Float,
        trimOffsetDeg: Float
    ): List<Pair<Float, Float>> {
        val sNorm = min(trimStartPct, trimEndPct).coerceIn(0f, 100f) / 100f
        val eNorm = max(trimStartPct, trimEndPct).coerceIn(0f, 100f) / 100f
        val len = eNorm - sNorm
        if (len <= 0.0001f) return emptyList()
        if (len >= 0.9999f) return listOf(0f to 1f)

        val offsetNorm = ((trimOffsetDeg / 360f) % 1f + 1f) % 1f
        val f0 = (sNorm + offsetNorm) % 1f
        val f1 = f0 + len
        return if (f1 <= 1f) {
            listOf(f0 to f1)
        } else {
            listOf(f0 to 1f, 0f to (f1 - 1f))
        }
    }

    /**
     * Extracts trimmed vector sub-segments from [sourcePath] using Android's [PathMeasure].
     */
    fun extractTrimmedPath(
        sourcePath: Path,
        trimStartPct: Float,
        trimEndPct: Float,
        trimOffsetDeg: Float
    ): Path {
        val segments = computeTrimSegments(trimStartPct, trimEndPct, trimOffsetDeg)
        if (segments.isEmpty()) return Path()
        if (segments.size == 1 && segments[0].first <= 0.0001f && segments[0].second >= 0.9999f) {
            return sourcePath
        }

        val out = Path()
        val pm = PathMeasure(sourcePath, false)
        do {
            val contourLen = pm.length
            if (contourLen > 0.001f) {
                for ((f0, f1) in segments) {
                    val d0 = (f0 * contourLen).coerceIn(0f, contourLen)
                    val d1 = (f1 * contourLen).coerceIn(0f, contourLen)
                    if (d1 - d0 > 0.001f) {
                        pm.getSegment(d0, d1, out, true)
                    }
                }
            }
        } while (pm.nextContour())
        return out
    }

    private fun buildBitmapCacheKey(
        layer: MotionLayer,
        safeTrack: Float,
        trimStart: Float,
        trimEnd: Float,
        trimOffset: Float
    ): BitmapCacheKey {
        val trimActive = layer.type == LayerType.SHAPE && layer.trimPath.enabled
        return BitmapCacheKey(
            layerType = layer.type,
            text = layer.text,
            font = layer.font,
            customFontId = layer.customFontId,
            fontSize = (layer.fontSize * 10f).toInt(),
            bold = layer.fontWeightBold,
            textColor = layer.textColorHex,
            direction = layer.textDirection,
            align = layer.textAlign,
            trackingKey = (safeTrack * 10f).toInt(),
            lineHeightKey = (layer.lineHeightMultiplier * 100f).toInt(),
            shapeKind = layer.shapeKind,
            shapeW = layer.shapeWidth.toInt(),
            shapeH = layer.shapeHeight.toInt(),
            fillEnabled = layer.fillEnabled,
            fillColor = layer.fillColorHex,
            strokeColor = layer.strokeColorHex,
            strokeWidth = (layer.strokeWidth * 10f).toInt(),
            strokeLineCap = layer.strokeLineCap,
            cornerRadius = layer.cornerRadius.toInt(),
            trimEnabled = trimActive,
            trimStartKey = if (trimActive) (trimStart * 10f).roundToInt() else 0,
            trimEndKey = if (trimActive) (trimEnd * 10f).roundToInt() else 1000,
            trimOffsetKey = if (trimActive) (trimOffset * 10f).roundToInt() else 0
        )
    }

    fun getOrRenderOffscreen(
        context: Context,
        layer: MotionLayer,
        evaluatedTracking: Float,
        trimStart: Float = layer.trimPath.start,
        trimEnd: Float = layer.trimPath.end,
        trimOffset: Float = layer.trimPath.offset
    ): OffscreenLayerBitmap {
        val safeTrack = ArabicTextEngine.safeTrackingPx(layer.text, evaluatedTracking)
        val key = buildBitmapCacheKey(layer, safeTrack, trimStart, trimEnd, trimOffset)

        synchronized(bitmapCache) {
            bitmapCache[key]?.let { if (!it.bitmap.isRecycled) return it }
        }

        val rendered = renderLayerToOffscreen(context, layer, safeTrack, trimStart, trimEnd, trimOffset)
        synchronized(bitmapCache) {
            if (bitmapCache.size >= 32) {
                val eldestKey = bitmapCache.entries.iterator().next().key
                bitmapCache.remove(eldestKey)
            }
            bitmapCache[key] = rendered
        }
        return rendered
    }

    fun measureLayerContentSize(
        context: Context,
        layer: MotionLayer,
        evaluatedTracking: Float
    ): Pair<Float, Float> {
        return when (layer.type) {
            LayerType.TEXT -> {
                val offscreen = getOrRenderOffscreen(context, layer, evaluatedTracking)
                offscreen.contentWidth to offscreen.contentHeight
            }
            LayerType.SHAPE -> layer.shapeWidth.coerceAtLeast(8f) to layer.shapeHeight.coerceAtLeast(8f)
            LayerType.NULL -> 72f to 72f
        }
    }

    private fun renderLayerToOffscreen(
        context: Context,
        layer: MotionLayer,
        safeTracking: Float,
        trimStart: Float,
        trimEnd: Float,
        trimOffset: Float
    ): OffscreenLayerBitmap {
        return when (layer.type) {
            LayerType.TEXT -> renderTextOffscreen(context, layer, safeTracking)
            LayerType.SHAPE -> renderShapeOffscreen(layer, trimStart, trimEnd, trimOffset)
            LayerType.NULL -> {
                val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                OffscreenLayerBitmap(bmp, 72f, 72f, 0f, 0f)
            }
        }
    }

    private fun renderTextOffscreen(
        context: Context,
        layer: MotionLayer,
        safeTracking: Float
    ): OffscreenLayerBitmap {
        val colorInt = parseColorSafe(layer.textColorHex, Color.WHITE)
        val measured = ArabicTextEngine.buildMeasuredLayout(context, layer, safeTracking, colorInt)
        // Generous padding protects Arabic diacritics (harakat), tall ascenders, and deep descenders
        val padX = max(56f, layer.fontSize * 0.55f)
        val padY = max(56f, layer.fontSize * 0.65f)

        val bmpW = min(2400, max(16, ceil(measured.contentWidth + padX * 2f).toInt()))
        val bmpH = min(2400, max(16, ceil(measured.contentHeight + padY * 2f).toInt()))

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.save()
        canvas.translate(padX, padY)
        measured.staticLayout.draw(canvas)
        canvas.restore()

        return OffscreenLayerBitmap(
            bitmap = bitmap,
            contentWidth = measured.contentWidth,
            contentHeight = measured.contentHeight,
            padX = padX,
            padY = padY
        )
    }

    private fun renderShapeOffscreen(
        layer: MotionLayer,
        trimStart: Float,
        trimEnd: Float,
        trimOffset: Float
    ): OffscreenLayerBitmap {
        val w = layer.shapeWidth.coerceIn(4f, 1800f)
        val h = layer.shapeHeight.coerceIn(4f, 1800f)
        val effectiveLineStrokeW = if (layer.strokeWidth > 0.1f) layer.strokeWidth else max(2f, h)
        val strokePad = if (layer.shapeKind == ShapeKind.LINE) effectiveLineStrokeW else layer.strokeWidth
        val pad = max(24f, strokePad + 16f)
        val bmpW = min(2200, max(16, ceil(w + pad * 2f).toInt()))
        val bmpH = min(2200, max(16, ceil(h + pad * 2f).toInt()))

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(pad, pad, pad + w, pad + h)

        val paintCap = when (layer.strokeLineCap) {
            StrokeLineCap.BUTT -> Paint.Cap.BUTT
            StrokeLineCap.ROUND -> Paint.Cap.ROUND
            StrokeLineCap.SQUARE -> Paint.Cap.SQUARE
        }

        val sourcePath = Path().apply {
            when (layer.shapeKind) {
                ShapeKind.RECTANGLE -> {
                    val r = layer.cornerRadius.coerceIn(0f, min(w, h) * 0.5f)
                    addRoundRect(rect, r, r, Path.Direction.CW)
                }
                ShapeKind.CIRCLE -> {
                    addOval(rect, Path.Direction.CW)
                }
                ShapeKind.LINE -> {
                    val midY = rect.centerY()
                    moveTo(rect.left, midY)
                    lineTo(rect.right, midY)
                }
            }
        }

        val drawPath = if (layer.trimPath.enabled) {
            extractTrimmedPath(sourcePath, trimStart, trimEnd, trimOffset)
        } else {
            sourcePath
        }

        when (layer.shapeKind) {
            ShapeKind.RECTANGLE, ShapeKind.CIRCLE -> {
                if (layer.fillEnabled) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.FILL
                        color = parseColorSafe(layer.fillColorHex, Color.parseColor("#F59E0B"))
                    }
                    canvas.drawPath(drawPath, fillPaint)
                }
                if (layer.strokeWidth > 0.1f) {
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = layer.strokeWidth
                        strokeCap = paintCap
                        strokeJoin = Paint.Join.ROUND
                        color = parseColorSafe(layer.strokeColorHex, Color.WHITE)
                    }
                    canvas.drawPath(drawPath, strokePaint)
                }
            }
            ShapeKind.LINE -> {
                val lineColor = if (layer.strokeWidth > 0.1f) {
                    parseColorSafe(layer.strokeColorHex, parseColorSafe(layer.fillColorHex, Color.parseColor("#F59E0B")))
                } else {
                    parseColorSafe(layer.fillColorHex, Color.parseColor("#F59E0B"))
                }
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = effectiveLineStrokeW
                    strokeCap = paintCap
                    strokeJoin = Paint.Join.ROUND
                    color = lineColor
                }
                canvas.drawPath(drawPath, linePaint)
            }
        }

        return OffscreenLayerBitmap(
            bitmap = bitmap,
            contentWidth = w,
            contentHeight = h,
            padX = pad,
            padY = pad
        )
    }

    /**
     * Generates or fetches a cached, deterministic premultiplied-RGBA blurred bloom bitmap
     * with generous margin padding so glow never clips and exports with crisp transparent alpha.
     */
    private fun getOrBuildGlowBitmap(
        baseKey: BitmapCacheKey,
        srcBitmap: Bitmap,
        radiusPx: Float,
        useLayerColor: Boolean,
        glowColorHex: String
    ): GlowLayerBitmap {
        val clampedRadius = radiusPx.coerceIn(1f, 80f)
        val glowKey = GlowCacheKey(
            baseKey = baseKey,
            radiusKey = (clampedRadius * 2f).roundToInt(),
            useLayerColor = useLayerColor,
            glowColorHex = if (useLayerColor) "" else glowColorHex
        )

        synchronized(glowCache) {
            glowCache[glowKey]?.let { if (!it.bitmap.isRecycled) return it }
        }

        val pad = ceil(clampedRadius * 2.2f).toInt().coerceAtLeast(8)
        val fullW = srcBitmap.width + pad * 2
        val fullH = srcBitmap.height + pad * 2
        // Downscale by 0.5x when radius is moderate/large for fast, silky-smooth Gaussian blur
        val downscale = when {
            clampedRadius >= 20f -> 0.5f
            clampedRadius >= 10f -> 0.65f
            else -> 1f
        }
        val blurW = max(8, (fullW * downscale).roundToInt()).coerceAtMost(1400)
        val blurH = max(8, (fullH * downscale).roundToInt()).coerceAtMost(1400)
        val actualScaleX = blurW.toFloat() / fullW.toFloat()
        val actualScaleY = blurH.toFloat() / fullH.toFloat()

        val glowBmp = Bitmap.createBitmap(blurW, blurH, Bitmap.Config.ARGB_8888)
        val gCanvas = Canvas(glowBmp)
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (!useLayerColor) {
            val tint = parseColorSafe(glowColorHex, Color.parseColor("#F59E0B"))
            drawPaint.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        }
        val dst = RectF(
            pad * actualScaleX,
            pad * actualScaleY,
            (pad + srcBitmap.width) * actualScaleX,
            (pad + srcBitmap.height) * actualScaleY
        )
        gCanvas.drawBitmap(srcBitmap, null, dst, drawPaint)

        val scaledRadius = max(1, (clampedRadius * min(actualScaleX, actualScaleY) * 0.65f).roundToInt())
        applyPremultipliedSeparableBlur(glowBmp, scaledRadius, passes = 2)

        val result = GlowLayerBitmap(
            bitmap = glowBmp,
            spanWidth = fullW.toFloat(),
            spanHeight = fullH.toFloat()
        )
        synchronized(glowCache) {
            if (glowCache.size >= 20) {
                val eldest = glowCache.entries.iterator().next().key
                glowCache.remove(eldest)
            }
            glowCache[glowKey] = result
        }
        return result
    }

    /**
     * Pure deterministic O(W*H) premultiplied RGBA separable box blur (2 passes approximates Gaussian).
     * Runs identically on hardware and software canvases with zero dark fringes on transparent alpha.
     */
    internal fun applyPremultipliedSeparableBlur(bitmap: Bitmap, radius: Int, passes: Int = 2) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1 || radius <= 0) return

        val count = w * h
        val pixels = IntArray(count)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var rBuf = IntArray(count)
        var gBuf = IntArray(count)
        var bBuf = IntArray(count)
        var aBuf = IntArray(count)

        // Convert to premultiplied RGBA
        for (i in 0 until count) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            if (a != 0) {
                aBuf[i] = a
                rBuf[i] = (((px ushr 16) and 0xFF) * a + 127) / 255
                gBuf[i] = (((px ushr 8) and 0xFF) * a + 127) / 255
                bBuf[i] = ((px and 0xFF) * a + 127) / 255
            }
        }

        var tmpR = IntArray(count)
        var tmpG = IntArray(count)
        var tmpB = IntArray(count)
        var tmpA = IntArray(count)

        val rClamped = radius.coerceIn(1, max(w, h))
        val window = rClamped * 2 + 1

        repeat(passes.coerceIn(1, 3)) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOff = y * w
                var sumR = 0
                var sumG = 0
                var sumB = 0
                var sumA = 0
                for (dx in -rClamped..rClamped) {
                    val sx = dx.coerceIn(0, w - 1)
                    val idx = rowOff + sx
                    sumR += rBuf[idx]
                    sumG += gBuf[idx]
                    sumB += bBuf[idx]
                    sumA += aBuf[idx]
                }
                for (x in 0 until w) {
                    val outIdx = rowOff + x
                    tmpR[outIdx] = sumR / window
                    tmpG[outIdx] = sumG / window
                    tmpB[outIdx] = sumB / window
                    tmpA[outIdx] = sumA / window

                    val remX = (x - rClamped).coerceIn(0, w - 1)
                    val addX = (x + rClamped + 1).coerceIn(0, w - 1)
                    val remIdx = rowOff + remX
                    val addIdx = rowOff + addX
                    sumR += rBuf[addIdx] - rBuf[remIdx]
                    sumG += gBuf[addIdx] - gBuf[remIdx]
                    sumB += bBuf[addIdx] - bBuf[remIdx]
                    sumA += aBuf[addIdx] - aBuf[remIdx]
                }
            }

            // Vertical pass
            for (x in 0 until w) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                var sumA = 0
                for (dy in -rClamped..rClamped) {
                    val sy = dy.coerceIn(0, h - 1)
                    val idx = sy * w + x
                    sumR += tmpR[idx]
                    sumG += tmpG[idx]
                    sumB += tmpB[idx]
                    sumA += tmpA[idx]
                }
                for (y in 0 until h) {
                    val outIdx = y * w + x
                    rBuf[outIdx] = sumR / window
                    gBuf[outIdx] = sumG / window
                    bBuf[outIdx] = sumB / window
                    aBuf[outIdx] = sumA / window

                    val remY = (y - rClamped).coerceIn(0, h - 1)
                    val addY = (y + rClamped + 1).coerceIn(0, h - 1)
                    val remIdx = remY * w + x
                    val addIdx = addY * w + x
                    sumR += tmpR[addIdx] - tmpR[remIdx]
                    sumG += tmpG[addIdx] - tmpG[remIdx]
                    sumB += tmpB[addIdx] - tmpB[remIdx]
                    sumA += tmpA[addIdx] - tmpA[remIdx]
                }
            }
        }

        // Un-premultiply back to straight ARGB_8888 cleanly (zero dark alpha halo)
        for (i in 0 until count) {
            val a = aBuf[i].coerceIn(0, 255)
            if (a == 0) {
                pixels[i] = 0
            } else {
                val r = ((rBuf[i] * 255) / a).coerceIn(0, 255)
                val g = ((gBuf[i] * 255) / a).coerceIn(0, 255)
                val b = ((bBuf[i] * 255) / a).coerceIn(0, 255)
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applyAdditiveBlend(paint: Paint) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = BlendMode.PLUS
        } else {
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        }
    }

    /**
     * Draws an evaluated layer onto [canvas] in the layer's local content coordinate space
     * (origin at visual center of the layer), including Glow/Bloom, Slice, and Voronoi Shatter.
     */
    fun drawLayerContent(
        context: Context,
        canvas: Canvas,
        state: EvaluatedLayerState,
        opacityScale: Float = 1f,
        tintColorInt: Int? = null
    ) {
        val layer = state.layer
        if (layer.type == LayerType.NULL) return

        val safeTrack = ArabicTextEngine.safeTrackingPx(layer.text, state.tracking)
        val baseKey = buildBitmapCacheKey(layer, safeTrack, state.trimStart, state.trimEnd, state.trimOffset)
        val offscreen = getOrRenderOffscreen(
            context = context,
            layer = layer,
            evaluatedTracking = state.tracking,
            trimStart = state.trimStart,
            trimEnd = state.trimEnd,
            trimOffset = state.trimOffset
        )
        val bmp = offscreen.bitmap
        val effectiveOpacityFrac = ((state.opacity / 100f) * opacityScale).coerceIn(0f, 1f)
        val alphaInt = (effectiveOpacityFrac * 255f).roundToInt().coerceIn(0, 255)
        if (alphaInt <= 0) return

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = alphaInt
            if (tintColorInt != null) {
                colorFilter = PorterDuffColorFilter(tintColorInt, PorterDuff.Mode.SRC_ATOP)
            }
        }

        val halfBmpW = bmp.width * 0.5f
        val halfBmpH = bmp.height * 0.5f

        val shatterOn = layer.shatterEffect.enabled && abs(state.shatterProgress) > 0.001f
        val sliceOn = layer.sliceEffect.enabled &&
            (abs(state.sliceSplitDistance) > 0.001f || abs(state.sliceSlideOffset) > 0.001f)
        val glowOn = layer.glowEffect.enabled && state.glowIntensity > 0.5f && state.glowRadius > 0.5f

        if (glowOn) {
            val glowCfg = layer.glowEffect
            val glowUseColor = glowCfg.useLayerColor && tintColorInt == null
            val glowHex = if (tintColorInt != null) {
                String.format("#%06X", tintColorInt and 0xFFFFFF)
            } else {
                glowCfg.colorHex
            }
            val glowLayer = getOrBuildGlowBitmap(
                baseKey = baseKey,
                srcBitmap = bmp,
                radiusPx = state.glowRadius,
                useLayerColor = glowUseColor,
                glowColorHex = glowHex
            )

            val intensityFrac = (state.glowIntensity / 100f).coerceIn(0f, 2f)
            val underAlpha = (effectiveOpacityFrac * min(1f, intensityFrac) * 255f).roundToInt().coerceIn(0, 255)
            val overBoostAlpha = if (intensityFrac > 1f) {
                (effectiveOpacityFrac * (intensityFrac - 1f) * 0.85f * 255f).roundToInt().coerceIn(0, 255)
            } else 0

            // 1. Primary soft bloom pass behind crisp layer (clean alpha on transparent PNGs!)
            if (underAlpha > 0) {
                val underPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = underAlpha
                }
                drawGlowPass(
                    canvas = canvas,
                    glowLayer = glowLayer,
                    layer = layer,
                    state = state,
                    shatterOn = shatterOn,
                    sliceOn = sliceOn,
                    paint = underPaint
                )
            }

            // 2. Razor-sharp primary layer content on top (preserves crisp connected Arabic glyphs)
            canvas.save()
            canvas.translate(-halfBmpW, -halfBmpH)
            when {
                shatterOn -> drawShattered(canvas, bmp, layer, state.shatterProgress, bitmapPaint)
                sliceOn -> drawSliced(canvas, bmp, layer, state.sliceSplitDistance, state.sliceSlideOffset, bitmapPaint)
                else -> canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
            }
            canvas.restore()

            // 3. Additive hot-bloom boost when intensity > 100%
            if (overBoostAlpha > 0) {
                val boostPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = overBoostAlpha
                    applyAdditiveBlend(this)
                }
                drawGlowPass(
                    canvas = canvas,
                    glowLayer = glowLayer,
                    layer = layer,
                    state = state,
                    shatterOn = shatterOn,
                    sliceOn = sliceOn,
                    paint = boostPaint
                )
            }
        } else {
            canvas.save()
            canvas.translate(-halfBmpW, -halfBmpH)
            when {
                shatterOn -> drawShattered(canvas, bmp, layer, state.shatterProgress, bitmapPaint)
                sliceOn -> drawSliced(canvas, bmp, layer, state.sliceSplitDistance, state.sliceSlideOffset, bitmapPaint)
                else -> canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
            }
            canvas.restore()
        }
    }

    private fun drawGlowPass(
        canvas: Canvas,
        glowLayer: GlowLayerBitmap,
        layer: MotionLayer,
        state: EvaluatedLayerState,
        shatterOn: Boolean,
        sliceOn: Boolean,
        paint: Paint
    ) {
        val halfSpanW = glowLayer.spanWidth * 0.5f
        val halfSpanH = glowLayer.spanHeight * 0.5f
        val scaleX = glowLayer.spanWidth / glowLayer.bitmap.width.toFloat().coerceAtLeast(1f)
        val scaleY = glowLayer.spanHeight / glowLayer.bitmap.height.toFloat().coerceAtLeast(1f)

        canvas.save()
        canvas.translate(-halfSpanW, -halfSpanH)
        canvas.scale(scaleX, scaleY)
        when {
            shatterOn -> drawShattered(canvas, glowLayer.bitmap, layer, state.shatterProgress, paint)
            sliceOn -> drawSliced(canvas, glowLayer.bitmap, layer, state.sliceSplitDistance / scaleX, state.sliceSlideOffset / scaleX, paint)
            else -> {
                val src = Rect(0, 0, glowLayer.bitmap.width, glowLayer.bitmap.height)
                canvas.drawBitmap(glowLayer.bitmap, src, src, paint)
            }
        }
        canvas.restore()
    }

    private fun drawSliced(
        canvas: Canvas,
        bmp: Bitmap,
        layer: MotionLayer,
        splitDistance: Float,
        slideOffset: Float,
        paint: Paint
    ) {
        val rad = layer.sliceEffect.cutAngleDeg * PI / 180.0
        val tx = cos(rad).toFloat()
        val ty = sin(rad).toFloat()
        val nx = -ty
        val ny = tx

        val cx = bmp.width * 0.5f + nx * layer.sliceEffect.cutOffset
        val cy = bmp.height * 0.5f + ny * layer.sliceEffect.cutOffset
        val extent = max(bmp.width, bmp.height) * 3f

        fun buildHalfPlanePath(sideSign: Float): Path {
            val p1x = cx - tx * extent
            val p1y = cy - ty * extent
            val p2x = cx + tx * extent
            val p2y = cy + ty * extent
            val p3x = p2x + nx * sideSign * extent
            val p3y = p2y + ny * sideSign * extent
            val p4x = p1x + nx * sideSign * extent
            val p4y = p1y + ny * sideSign * extent
            return Path().apply {
                moveTo(p1x, p1y)
                lineTo(p2x, p2y)
                lineTo(p3x, p3y)
                lineTo(p4x, p4y)
                close()
            }
        }

        val halfSplit = splitDistance * 0.5f
        val halfSlide = slideOffset * 0.5f

        // Positive half
        canvas.save()
        canvas.translate(nx * halfSplit + tx * halfSlide, ny * halfSplit + ty * halfSlide)
        canvas.clipPath(buildHalfPlanePath(1f))
        canvas.drawBitmap(bmp, 0f, 0f, paint)
        canvas.restore()

        // Negative half
        canvas.save()
        canvas.translate(-nx * halfSplit - tx * halfSlide, -ny * halfSplit - ty * halfSlide)
        canvas.clipPath(buildHalfPlanePath(-1f))
        canvas.drawBitmap(bmp, 0f, 0f, paint)
        canvas.restore()
    }

    private fun drawShattered(
        canvas: Canvas,
        bmp: Bitmap,
        layer: MotionLayer,
        progressPercent: Float,
        paint: Paint
    ) {
        val cfg = layer.shatterEffect
        val shards = VoronoiShatter.getShards(bmp.width, bmp.height, cfg.shardCount, cfg.seed)
        val p = progressPercent / 100f
        val forceRad = cfg.forceAngleDeg * PI / 180.0
        val forceDirX = cos(forceRad).toFloat()
        val forceDirY = sin(forceRad).toFloat()

        for (shard in shards) {
            val dirX = shard.radialDirX * 0.55f + forceDirX * 0.65f
            val dirY = shard.radialDirY * 0.55f + forceDirY * 0.65f

            val moveX = dirX * cfg.forceStrength * shard.speedFactor * p
            val moveY = dirY * cfg.forceStrength * shard.speedFactor * p + 0.5f * cfg.gravity * p * p
            val rotDeg = cfg.rotationSpread * shard.spinFactor * p

            canvas.save()
            canvas.translate(moveX, moveY)
            canvas.rotate(rotDeg, shard.centroidX, shard.centroidY)
            canvas.clipPath(shard.toAndroidPath())
            canvas.drawBitmap(bmp, 0f, 0f, paint)
            canvas.restore()
        }
    }
}
