package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.model.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dedicated offline deterministic frame renderer and PNG Sequence (.zip) exporter.
 * Strictly read-only on [StudioProject]. Reuses a fixed pool of offscreen Bitmaps and
 * uses row-striped premultiplied RGBA accumulation for 4K-safe multi-sample Motion Blur
 * with zero dark alpha fringes and zero per-frame Bitmap allocations.
 */
object ExportRenderer {

    private const val MOTION_BLUR_STRIP_HEIGHT = 256

    /**
     * Renders a single deterministic composition frame at fractional [compFrame] into [canvas]
     * scaled to [targetWidth] x [targetHeight], with optional [stripOffsetY] for strip rendering.
     */
    fun renderFrameToCanvas(
        context: Context,
        project: StudioProject,
        compFrame: Float,
        canvas: Canvas,
        targetWidth: Int,
        targetHeight: Int,
        backgroundMode: ExportBackgroundMode,
        customBackgroundHex: String,
        stripOffsetY: Int = 0
    ) {
        val comp = project.composition
        val scaleX = targetWidth.toFloat() / comp.width.toFloat().coerceAtLeast(1f)
        val scaleY = targetHeight.toFloat() / comp.height.toFloat().coerceAtLeast(1f)

        // 1. Clear / fill background
        when (backgroundMode) {
            ExportBackgroundMode.TRANSPARENT -> {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            }
            ExportBackgroundMode.CHROMA_GREEN -> {
                canvas.drawColor(Color.rgb(0, 255, 0))
            }
            ExportBackgroundMode.SOLID_CUSTOM -> {
                val bgColor = OffscreenEffectsEngine.parseColorSafe(
                    customBackgroundHex,
                    Color.parseColor("#101217")
                )
                canvas.drawColor(bgColor)
            }
        }

        val boundsRect = RectF(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat())

        // 2. Render visible layers bottom-to-top via shared LayerCompositor
        // (supports Blend Modes, Glow, Trim Paths, Echo Trails, Deterministic Shake, Masks & Track Mattes)
        LayerCompositor.renderCompositionLayers(
            context = context,
            canvas = canvas,
            project = project,
            compFrame = compFrame,
            boundsRect = boundsRect
        ) { targetCanvas ->
            if (stripOffsetY != 0) targetCanvas.translate(0f, -stripOffsetY.toFloat())
            targetCanvas.scale(scaleX, scaleY)
        }
    }

    /**
     * Pure premultiplied RGBA sub-frame pixel accumulator.
     * Prevents dark fringes/haloes along anti-aliased transparent edges.
     */
    fun accumulatePremultipliedSubFrame(
        subPixels: IntArray,
        pixelCount: Int,
        accR: IntArray,
        accG: IntArray,
        accB: IntArray,
        accA: IntArray
    ) {
        for (i in 0 until pixelCount) {
            val px = subPixels[i]
            val a = (px ushr 24) and 0xFF
            if (a != 0) {
                accA[i] += a
                accR[i] += ((px ushr 16) and 0xFF) * a
                accG[i] += ((px ushr 8) and 0xFF) * a
                accB[i] += (px and 0xFF) * a
            }
        }
    }

    /**
     * Resolves premultiplied RGBA accumulators back into straight ARGB_8888 pixels.
     */
    fun resolvePremultipliedPixels(
        sampleCount: Int,
        pixelCount: Int,
        accR: IntArray,
        accG: IntArray,
        accB: IntArray,
        accA: IntArray,
        outPixels: IntArray
    ) {
        for (i in 0 until pixelCount) {
            val sumA = accA[i]
            if (sumA <= 0) {
                outPixels[i] = 0
            } else {
                val outA = (sumA / sampleCount).coerceIn(0, 255)
                val outR = (accR[i] / sumA).coerceIn(0, 255)
                val outG = (accG[i] / sumA).coerceIn(0, 255)
                val outB = (accB[i] / sumA).coerceIn(0, 255)
                outPixels[i] = (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
    }

    suspend fun exportPngSequenceZip(
        context: Context,
        project: StudioProject,
        config: PngExportConfig,
        onProgress: (ExportProgress) -> Unit
    ): Result<ExportArtifact> = withContext(Dispatchers.Default) {
        val comp = project.composition
        val (targetW, targetH) = config.resolution.dimensionsFor(comp.aspectRatio)
        val durationSec = comp.durationFrames.toDouble() / comp.fps.coerceAtLeast(1).toDouble()
        val totalFrames = ceil(durationSec * config.fps.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        val sampleCount = config.motionBlur.samples
        val shutterFramesInExportSpace = (config.shutterAngleDeg / 360f).coerceIn(0f, 1f)

        val baseName = ExportFileHelper.sanitizeFileBaseName(project.name)
        val suggestedName = "FrameCut_${baseName}_png.zip"
        val outFile = File(ExportFileHelper.getExportCacheDir(context), "export_${System.currentTimeMillis()}.zip")

        // Fixed reusable Bitmap pool (strictly allocated ONCE outside frame loop)
        var outputBitmap: Bitmap? = null
        var stripBitmap: Bitmap? = null
        val startMs = System.currentTimeMillis()

        try {
            outputBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val outputCanvas = Canvas(outputBitmap)

            val useMotionBlur = sampleCount > 1 && shutterFramesInExportSpace > 0.001f
            val stripH = min(MOTION_BLUR_STRIP_HEIGHT, targetH)
            val stripMaxPixels = targetW * stripH
            val subPixels = if (useMotionBlur) IntArray(stripMaxPixels) else null
            val outStripPixels = if (useMotionBlur) IntArray(stripMaxPixels) else null
            val accR = if (useMotionBlur) IntArray(stripMaxPixels) else null
            val accG = if (useMotionBlur) IntArray(stripMaxPixels) else null
            val accB = if (useMotionBlur) IntArray(stripMaxPixels) else null
            val accA = if (useMotionBlur) IntArray(stripMaxPixels) else null
            val stripCanvas = if (useMotionBlur) {
                stripBitmap = Bitmap.createBitmap(targetW, stripH, Bitmap.Config.ARGB_8888)
                Canvas(stripBitmap)
            } else null

            withContext(Dispatchers.IO) {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile), 64 * 1024)).use { zipOut ->
                    // PNG is already zlib-compressed; fast zip level avoids CPU waste while streaming directly
                    zipOut.setLevel(Deflater.BEST_SPEED)

                    for (frameIdx in 0 until totalFrames) {
                        currentCoroutineContext().ensureActive()

                        val compFrameBase = (frameIdx.toDouble() / config.fps.toDouble()) * comp.fps.toDouble()
                        val shutterCompFrames = (shutterFramesInExportSpace.toDouble() / config.fps.toDouble()) * comp.fps.toDouble()

                        if (!useMotionBlur) {
                            renderFrameToCanvas(
                                context = context,
                                project = project,
                                compFrame = compFrameBase.toFloat(),
                                canvas = outputCanvas,
                                targetWidth = targetW,
                                targetHeight = targetH,
                                backgroundMode = config.backgroundMode,
                                customBackgroundHex = config.customBackgroundHex
                            )
                        } else {
                            // Row-striped premultiplied RGBA accumulation for 4K memory safety
                            var y0 = 0
                            while (y0 < targetH) {
                                currentCoroutineContext().ensureActive()
                                val curStripH = min(stripH, targetH - y0)
                                val count = targetW * curStripH
                                accR!!.fill(0, 0, count)
                                accG!!.fill(0, 0, count)
                                accB!!.fill(0, 0, count)
                                accA!!.fill(0, 0, count)

                                for (s in 0 until sampleCount) {
                                    val subOffset = ((s + 0.5) / sampleCount.toDouble() - 0.5) * shutterCompFrames
                                    val sampleFrame = (compFrameBase + subOffset).toFloat().coerceIn(0f, (comp.durationFrames - 1).toFloat())
                                    renderFrameToCanvas(
                                        context = context,
                                        project = project,
                                        compFrame = sampleFrame,
                                        canvas = stripCanvas!!,
                                        targetWidth = targetW,
                                        targetHeight = targetH,
                                        backgroundMode = config.backgroundMode,
                                        customBackgroundHex = config.customBackgroundHex,
                                        stripOffsetY = y0
                                    )
                                    stripBitmap!!.getPixels(subPixels!!, 0, targetW, 0, 0, targetW, curStripH)
                                    accumulatePremultipliedSubFrame(subPixels, count, accR, accG, accB, accA)
                                }

                                resolvePremultipliedPixels(sampleCount, count, accR, accG, accB, accA, outStripPixels!!)
                                outputBitmap.setPixels(outStripPixels, 0, targetW, 0, y0, targetW, curStripH)
                                y0 += curStripH
                            }
                        }

                        val entryName = String.format(Locale.US, "frame_%05d.png", frameIdx + 1)
                        zipOut.putNextEntry(ZipEntry(entryName))
                        outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, zipOut)
                        zipOut.closeEntry()

                        val done = frameIdx + 1
                        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        val avgPerFrame = elapsed.toDouble() / done.toDouble()
                        val eta = ((totalFrames - done) * avgPerFrame).roundToInt().toLong().coerceAtLeast(0L)
                        onProgress(
                            ExportProgress(
                                currentFrame = done,
                                totalFrames = totalFrames,
                                statusText = "Rendering frame $done / $totalFrames",
                                elapsedMs = elapsed,
                                etaMs = if (done < totalFrames) eta else 0L
                            )
                        )
                    }
                    zipOut.finish()
                }
            }

            val blurInfo = if (useMotionBlur) "${config.motionBlur.label} Blur (${config.shutterAngleDeg.toInt()}°)" else "No Blur"
            Result.success(
                ExportArtifact(
                    file = outFile,
                    suggestedFileName = suggestedName,
                    mimeType = "application/zip",
                    formatLabel = "PNG Sequence (.zip)",
                    summaryDetail = "$totalFrames frames · ${targetW}×${targetH} · ${config.fps}fps · ${config.backgroundMode.label} · $blurInfo"
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            Result.failure(t)
        } finally {
            runCatching { outputBitmap?.recycle() }
            runCatching { stripBitmap?.recycle() }
        }
    }
}
