package com.example.engine

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.model.CustomFontRepository
import com.example.model.LayerType
import com.example.model.MotionLayer
import com.example.model.StudioFont
import com.example.model.TextAlignMode
import com.example.model.TextDirectionMode
import kotlin.math.ceil
import kotlin.math.max

data class MeasuredTextLayout(
    val staticLayout: StaticLayout,
    val textPaint: TextPaint,
    val contentWidth: Float,
    val contentHeight: Float,
    val isRtl: Boolean
)

data class SplitWordPlacement(
    val word: String,
    val localCenterOffsetX: Float,
    val localCenterOffsetY: Float
)

object ArabicTextEngine {

    private val typefaceCache = mutableMapOf<StudioFont, Typeface>()

    fun containsArabic(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (
                code in 0x0600..0x06FF ||
                code in 0x0750..0x077F ||
                code in 0x08A0..0x08FF ||
                code in 0xFB50..0xFDFF ||
                code in 0xFE70..0xFEFF
            ) {
                return true
            }
        }
        return false
    }

    fun isEffectivelyRtl(text: String, mode: TextDirectionMode): Boolean = when (mode) {
        TextDirectionMode.RTL -> true
        TextDirectionMode.LTR -> false
        TextDirectionMode.AUTO -> containsArabic(text)
    }

    /**
     * Arabic cursive shaping breaks if letter-spacing (tracking) is non-zero.
     * Automatically forces 0f whenever Arabic characters are detected.
     */
    fun safeTrackingPx(text: String, requestedTracking: Float): Float =
        if (containsArabic(text)) 0f else requestedTracking

    fun getTypeface(context: Context, font: StudioFont): Typeface {
        return typefaceCache.getOrPut(font) {
            ResourcesCompat.getFont(context, font.fontResId) ?: Typeface.DEFAULT
        }
    }

    fun getTypeface(context: Context, layer: MotionLayer): Typeface {
        val customId = layer.customFontId
        if (!customId.isNullOrBlank()) {
            CustomFontRepository.loadTypeface(context, customId)?.let { return it }
        }
        return getTypeface(context, layer.font)
    }

    fun createTextPaint(
        context: Context,
        layer: MotionLayer,
        evaluatedTracking: Float,
        colorInt: Int
    ): TextPaint {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = getTypeface(context, layer)
            textSize = layer.fontSize.coerceAtLeast(8f)
            isFakeBoldText = layer.fontWeightBold
            color = colorInt
            val safeTrack = safeTrackingPx(layer.text, evaluatedTracking)
            // letterSpacing in Android TextPaint is in EM units
            letterSpacing = if (textSize > 0f) safeTrack / textSize else 0f
        }
        return paint
    }

    fun buildMeasuredLayout(
        context: Context,
        layer: MotionLayer,
        evaluatedTracking: Float,
        colorInt: Int
    ): MeasuredTextLayout {
        val text = layer.text.ifEmpty { " " }
        val isRtl = isEffectivelyRtl(text, layer.textDirection)
        val paint = createTextPaint(context, layer, evaluatedTracking, colorInt)

        val lines = text.split("\n")
        val maxLineWidth = lines.maxOfOrNull { line ->
            val measured = paint.measureText(line.ifEmpty { " " })
            measured
        } ?: 40f

        val layoutWidth = max(16, ceil(maxLineWidth + 8f).toInt())
        val alignment = when (layer.textAlign) {
            TextAlignMode.LEFT -> if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            TextAlignMode.RIGHT -> if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
            TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
        }
        val heuristic = if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR

        val staticLayout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, layoutWidth)
            .setAlignment(alignment)
            .setTextDirection(heuristic)
            .setLineSpacing(0f, layer.lineHeightMultiplier.coerceIn(0.8f, 2.5f))
            .setIncludePad(true)
            .build()

        return MeasuredTextLayout(
            staticLayout = staticLayout,
            textPaint = paint,
            contentWidth = staticLayout.width.toFloat(),
            contentHeight = staticLayout.height.toFloat(),
            isRtl = isRtl
        )
    }

    /**
     * Measures every whitespace-delimited word inside a multi-word Text layer using Android's
     * HarfBuzz/BiDi StaticLayout selection path, guaranteeing pixel-exact visual X/Y alignment
     * for pure Arabic RTL, English LTR, and mixed BiDi text.
     */
    fun computeWordPlacements(
        context: Context,
        layer: MotionLayer,
        evaluatedTracking: Float
    ): List<SplitWordPlacement> {
        val fullText = layer.text
        if (fullText.isBlank()) return emptyList()

        val measured = buildMeasuredLayout(context, layer, evaluatedTracking, android.graphics.Color.WHITE)
        val layout = measured.staticLayout
        val totalCenterX = measured.contentWidth * 0.5f
        val totalCenterY = measured.contentHeight * 0.5f

        val results = mutableListOf<SplitWordPlacement>()
        val wordRegex = Regex("\\S+")
        val path = Path()
        val rect = RectF()

        for (match in wordRegex.findAll(fullText)) {
            val start = match.range.first
            val end = match.range.last + 1
            val word = match.value

            path.reset()
            layout.getSelectionPath(start, end, path)
            path.computeBounds(rect, true)

            val wordCenterX: Float
            val wordCenterY: Float
            if (rect.width() > 0.5f && rect.height() > 0.5f) {
                wordCenterX = rect.centerX()
                wordCenterY = rect.centerY()
            } else {
                val lineIdx = layout.getLineForOffset(start)
                val x1 = layout.getPrimaryHorizontal(start)
                val x2 = layout.getPrimaryHorizontal(end)
                wordCenterX = (x1 + x2) * 0.5f
                wordCenterY = (layout.getLineTop(lineIdx) + layout.getLineBottom(lineIdx)) * 0.5f
            }

            results.add(
                SplitWordPlacement(
                    word = word,
                    localCenterOffsetX = wordCenterX - totalCenterX,
                    localCenterOffsetY = wordCenterY - totalCenterY
                )
            )
        }
        return results
    }

    /**
     * Converts a multi-word Text layer into independent word layers placed at their exact
     * original visual positions in the parent's coordinate space.
     */
    fun splitLayerIntoWordLayers(
        context: Context,
        source: MotionLayer,
        allLayersById: Map<String, MotionLayer>,
        frame: Float,
        idFactory: (Int) -> String
    ): List<MotionLayer> {
        if (source.type != LayerType.TEXT) return emptyList()
        val evaluated = TransformEngine.evaluateLayer(source, allLayersById, frame)
        val placements = computeWordPlacements(context, source, evaluated.tracking)
        if (placements.size <= 1) return emptyList()

        val localPivotMatrix = Matrix2D.trs(
            x = evaluated.localX,
            y = evaluated.localY,
            rotationDeg = evaluated.localRotation,
            scaleXFraction = evaluated.localScaleX / 100f,
            scaleYFraction = evaluated.localScaleY / 100f
        )
        val localContentMatrix = localPivotMatrix * Matrix2D.translate(-source.anchorX, -source.anchorY)

        return placements.mapIndexed { idx, placement ->
            val (newLocalX, newLocalY) = localContentMatrix.mapPoint(
                placement.localCenterOffsetX,
                placement.localCenterOffsetY
            )
            source.copy(
                id = idFactory(idx),
                name = placement.word,
                text = placement.word,
                x = newLocalX,
                y = newLocalY,
                anchorX = 0f,
                anchorY = 0f,
                scaleX = evaluated.localScaleX,
                scaleY = evaluated.localScaleY,
                rotation = evaluated.localRotation,
                opacity = evaluated.opacity,
                tracking = safeTrackingPx(placement.word, evaluated.tracking),
                tracks = emptyMap()
            )
        }
    }
}
