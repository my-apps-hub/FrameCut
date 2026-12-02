package com.example.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DecodedAudioWaveform(
    val displayName: String,
    val durationMs: Long,
    val peaks: List<Float>
)

/**
 * Decodes local MP3, WAV, M4A, or AAC audio streams asynchronously on Dispatchers.IO using
 * Android's MediaExtractor + MediaCodec into a lightweight normalized amplitude peak array.
 */
object AudioWaveformDecoder {

    private const val TARGET_PEAK_BINS = 480
    private const val MAX_DECODE_WALL_MS = 12_000L

    suspend fun decodeWaveform(context: Context, uri: Uri): Result<DecodedAudioWaveform> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveDisplayName(context, uri)
                val extractor = MediaExtractor()
                var codec: MediaCodec? = null
                try {
                    extractor.setDataSource(context, uri, null)
                    var audioTrackIdx = -1
                    var audioFormat: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("audio/")) {
                            audioTrackIdx = i
                            audioFormat = fmt
                            break
                        }
                    }
                    require(audioTrackIdx >= 0 && audioFormat != null) { "No audio track found in file" }
                    extractor.selectTrack(audioTrackIdx)

                    val mime = audioFormat.getString(MediaFormat.KEY_MIME)
                        ?: error("Missing audio MIME type")
                    val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                        audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
                    } else {
                        10_000_000L
                    }
                    val durationMs = (durationUs / 1000L).coerceAtLeast(100L)

                    val rawPeaks = FloatArray(TARGET_PEAK_BINS)
                    val binCounts = IntArray(TARGET_PEAK_BINS)
                    var maxSeenDurationUs = durationUs

                    codec = MediaCodec.createDecoderByType(mime).apply {
                        configure(audioFormat, null, null, 0)
                        start()
                    }

                    val bufferInfo = MediaCodec.BufferInfo()
                    var inputDone = false
                    var outputDone = false
                    val startWallMs = System.currentTimeMillis()
                    var chunkCounter = 0

                    while (!outputDone && (System.currentTimeMillis() - startWallMs) < MAX_DECODE_WALL_MS) {
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)
                                if (inBuf != null) {
                                    val sampleSize = extractor.readSampleData(inBuf, 0)
                                    if (sampleSize < 0) {
                                        codec.queueInputBuffer(
                                            inIdx,
                                            0,
                                            0,
                                            0L,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        inputDone = true
                                    } else {
                                        val pts = extractor.sampleTime.coerceAtLeast(0L)
                                        codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                        extractor.advance()
                                    }
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                        when {
                            outIdx >= 0 -> {
                                val outBuf = codec.getOutputBuffer(outIdx)
                                if (outBuf != null && bufferInfo.size > 0) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                    val sampleCount = shortBuf.remaining()
                                    if (sampleCount > 0) {
                                        val ptsUs = bufferInfo.presentationTimeUs.coerceAtLeast(0L)
                                        if (ptsUs > maxSeenDurationUs) maxSeenDurationUs = ptsUs
                                        val bin = ((ptsUs.toDouble() / max(1L, durationUs).toDouble()) * (TARGET_PEAK_BINS - 1))
                                            .toInt()
                                            .coerceIn(0, TARGET_PEAK_BINS - 1)

                                        // Subsample stride inside large buffers to stay fast on long files
                                        val stride = max(1, sampleCount / 96)
                                        var peakAbs = 0
                                        var idx = 0
                                        while (idx < sampleCount) {
                                            val v = abs(shortBuf.get(idx).toInt())
                                            if (v > peakAbs) peakAbs = v
                                            idx += stride
                                        }
                                        val norm = (peakAbs / 32768f).coerceIn(0f, 1f)
                                        if (norm > rawPeaks[bin]) {
                                            rawPeaks[bin] = norm
                                        }
                                        binCounts[bin]++
                                    }
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                chunkCounter++
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    outputDone = true
                                }
                            }
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (inputDone && chunkCounter > 0) {
                                    // Give decoder a few cycles to flush
                                    if ((System.currentTimeMillis() - startWallMs) > MAX_DECODE_WALL_MS - 500L) {
                                        outputDone = true
                                    }
                                }
                            }
                        }
                    }

                    // Fill any empty bins between populated bins by neighbor interpolation
                    val filled = interpolateSparseBins(rawPeaks, binCounts)
                    val maxPeak = filled.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
                    val normalized = filled.map { (it / maxPeak).coerceIn(0.03f, 1f) }

                    DecodedAudioWaveform(
                        displayName = displayName,
                        durationMs = max(durationMs, maxSeenDurationUs / 1000L),
                        peaks = normalized
                    )
                } finally {
                    runCatching { codec?.stop() }
                    runCatching { codec?.release() }
                    runCatching { extractor.release() }
                }
            }
        }

    fun interpolateSparseBins(rawPeaks: FloatArray, binCounts: IntArray): FloatArray {
        val out = rawPeaks.copyOf()
        var lastPopulated = -1
        for (i in out.indices) {
            if (binCounts[i] > 0) {
                if (lastPopulated >= 0 && i - lastPopulated > 1) {
                    val gap = i - lastPopulated
                    val startVal = out[lastPopulated]
                    val endVal = out[i]
                    for (k in 1 until gap) {
                        val t = k.toFloat() / gap.toFloat()
                        out[lastPopulated + k] = startVal + (endVal - startVal) * t
                    }
                }
                lastPopulated = i
            }
        }
        return out
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (col >= 0) {
                            val name = cursor.getString(col)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Audio Track"
    }
}
