package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.Surface
import com.example.model.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Fast H.264 (.mp4) preview exporter using Android's MediaCodec input Surface + MediaMuxer.
 * Optionally muxes the imported audio track when present, unmuted, and MP4-muxer compatible.
 * Strictly read-only on [StudioProject] and safely cleans up codecs/temp files on cancel.
 */
object Mp4PreviewExporter {

    suspend fun exportMp4Preview(
        context: Context,
        project: StudioProject,
        config: Mp4ExportConfig,
        onProgress: (ExportProgress) -> Unit
    ): Result<ExportArtifact> = withContext(Dispatchers.Default) {
        val comp = project.composition
        val (rawW, rawH) = config.resolution.dimensionsFor(comp.aspectRatio)
        // Align to 16px multiples for maximum hardware/software H.264 encoder compatibility
        val targetW = (rawW / 16) * 16
        val targetH = (rawH / 16) * 16
        val fps = config.fps.coerceAtLeast(1)
        val durationSec = comp.durationFrames.toDouble() / comp.fps.coerceAtLeast(1).toDouble()
        val totalFrames = ceil(durationSec * fps).toInt().coerceAtLeast(1)
        val totalDurationUs = (totalFrames.toLong() * 1_000_000L) / fps.toLong()

        val baseName = ExportFileHelper.sanitizeFileBaseName(project.name)
        val suggestedName = "FrameCut_${baseName}.mp4"
        val outFile = File(ExportFileHelper.getExportCacheDir(context), "export_${System.currentTimeMillis()}.mp4")

        var encoder: MediaCodec? = null
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var frameBitmap: Bitmap? = null
        var audioExtractor: MediaExtractor? = null
        var audioMuxTrackIndex = -1
        var audioMuxed = false
        val startMs = System.currentTimeMillis()

        try {
            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, targetW, targetH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (targetW >= 1920) 10_000_000 else 5_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            // Inspect optional audio track for direct MP4 muxing (AAC / MP3)
            var audioFormatToMux: MediaFormat? = null
            if (config.includeAudio && project.audioTrack.hasAudio && !project.audioTrack.muted) {
                runCatching {
                    val ext = MediaExtractor()
                    ext.setDataSource(context, Uri.parse(project.audioTrack.uriString), null)
                    for (i in 0 until ext.trackCount) {
                        val fmt = ext.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime == MediaFormat.MIMETYPE_AUDIO_MPEG) {
                            ext.selectTrack(i)
                            audioExtractor = ext
                            audioFormatToMux = fmt
                            break
                        }
                    }
                    if (audioExtractor == null) ext.release()
                }
            }

            frameBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val bitmapCanvas = Canvas(frameBitmap)
            val dstRect = Rect(0, 0, targetW, targetH)
            val bufferInfo = MediaCodec.BufferInfo()
            var videoTrackIndex = -1

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackIndex = muxer.addTrack(encoder.outputFormat)
                                audioFormatToMux?.let { afmt ->
                                    runCatching {
                                        audioMuxTrackIndex = muxer.addTrack(afmt)
                                    }
                                }
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encodedBuf = encoder.getOutputBuffer(outIdx)
                            if (encodedBuf != null) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                    bufferInfo.size = 0
                                }
                                if (bufferInfo.size > 0 && muxerStarted && videoTrackIndex >= 0) {
                                    encodedBuf.position(bufferInfo.offset)
                                    encodedBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    muxer.writeSampleData(videoTrackIndex, encodedBuf, bufferInfo)
                                }
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            val bgMode = if (config.backgroundMode == ExportBackgroundMode.CHROMA_GREEN) {
                ExportBackgroundMode.CHROMA_GREEN
            } else {
                ExportBackgroundMode.SOLID_CUSTOM
            }

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()
                val compFrame = ((frameIdx.toDouble() / fps.toDouble()) * comp.fps.toDouble()).toFloat()

                ExportRenderer.renderFrameToCanvas(
                    context = context,
                    project = project,
                    compFrame = compFrame,
                    canvas = bitmapCanvas,
                    targetWidth = targetW,
                    targetHeight = targetH,
                    backgroundMode = bgMode,
                    customBackgroundHex = config.customBackgroundHex
                )

                val surfCanvas = inputSurface.lockCanvas(null)
                try {
                    surfCanvas.drawBitmap(frameBitmap, null, dstRect, null)
                } finally {
                    inputSurface.unlockCanvasAndPost(surfCanvas)
                }

                drainEncoder(endOfStream = false)

                val done = frameIdx + 1
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val eta = ((totalFrames - done) * (elapsed.toDouble() / done.toDouble())).roundToInt().toLong().coerceAtLeast(0L)
                onProgress(
                    ExportProgress(
                        currentFrame = done,
                        totalFrames = totalFrames,
                        statusText = "Encoding MP4 frame $done / $totalFrames",
                        elapsedMs = elapsed,
                        etaMs = if (done < totalFrames) eta else 0L
                    )
                )
            }

            drainEncoder(endOfStream = true)

            // Mux imported audio samples up to video duration
            val ext = audioExtractor
            if (muxerStarted && audioMuxTrackIndex >= 0 && ext != null) {
                onProgress(
                    ExportProgress(
                        currentFrame = totalFrames,
                        totalFrames = totalFrames,
                        statusText = "Muxing audio track...",
                        elapsedMs = System.currentTimeMillis() - startMs,
                        etaMs = 0L
                    )
                )
                val audioBuf = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val sampleSize = ext.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) break
                    val sampleTime = ext.sampleTime
                    if (sampleTime > totalDurationUs) break
                    audioInfo.offset = 0
                    audioInfo.size = sampleSize
                    audioInfo.presentationTimeUs = sampleTime.coerceAtLeast(0L)
                    audioInfo.flags = ext.sampleFlags
                    muxer.writeSampleData(audioMuxTrackIndex, audioBuf, audioInfo)
                    audioMuxed = true
                    ext.advance()
                }
            }

            val audioTag = if (audioMuxed) "With Audio" else "Video Only"
            Result.success(
                ExportArtifact(
                    file = outFile,
                    suggestedFileName = suggestedName,
                    mimeType = "video/mp4",
                    formatLabel = "H.264 MP4 Preview",
                    summaryDetail = "$totalFrames frames · ${targetW}×${targetH} · ${fps}fps · $audioTag"
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            Result.failure(t)
        } finally {
            runCatching { frameBitmap?.recycle() }
            runCatching { audioExtractor?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }
}
