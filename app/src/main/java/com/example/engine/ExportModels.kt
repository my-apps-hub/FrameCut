package com.example.engine

import com.example.model.AspectRatioPreset
import java.io.File

enum class ExportTab(val label: String) {
    PNG_SEQUENCE("PNG Seq (.zip)"),
    AFTER_EFFECTS("After Effects (.jsx)"),
    MP4_PREVIEW("MP4 Preview")
}

enum class ExportResolution(val label: String) {
    HD_720P("720p"),
    HD_1080P("1080p"),
    UHD_4K("4K UHD");

    fun dimensionsFor(aspectRatio: AspectRatioPreset): Pair<Int, Int> = when (this) {
        HD_720P -> when (aspectRatio) {
            AspectRatioPreset.RATIO_16_9 -> 1280 to 720
            AspectRatioPreset.RATIO_9_16 -> 720 to 1280
            AspectRatioPreset.RATIO_1_1 -> 720 to 720
        }
        HD_1080P -> when (aspectRatio) {
            AspectRatioPreset.RATIO_16_9 -> 1920 to 1080
            AspectRatioPreset.RATIO_9_16 -> 1080 to 1920
            AspectRatioPreset.RATIO_1_1 -> 1080 to 1080
        }
        UHD_4K -> when (aspectRatio) {
            AspectRatioPreset.RATIO_16_9 -> 3840 to 2160
            AspectRatioPreset.RATIO_9_16 -> 2160 to 3840
            AspectRatioPreset.RATIO_1_1 -> 2160 to 2160
        }
    }
}

enum class ExportBackgroundMode(val label: String) {
    TRANSPARENT("100% Alpha"),
    SOLID_CUSTOM("Solid Color"),
    CHROMA_GREEN("Chroma Green")
}

enum class MotionBlurSamples(val label: String, val samples: Int) {
    OFF("Off", 1),
    X4("4x", 4),
    X8("8x", 8)
}

data class PngExportConfig(
    val resolution: ExportResolution = ExportResolution.HD_1080P,
    val fps: Int = 30,
    val backgroundMode: ExportBackgroundMode = ExportBackgroundMode.TRANSPARENT,
    val customBackgroundHex: String = "#101217",
    val motionBlur: MotionBlurSamples = MotionBlurSamples.OFF,
    val shutterAngleDeg: Float = 180f
)

data class Mp4ExportConfig(
    val resolution: ExportResolution = ExportResolution.HD_720P,
    val fps: Int = 30,
    val backgroundMode: ExportBackgroundMode = ExportBackgroundMode.SOLID_CUSTOM,
    val customBackgroundHex: String = "#101217",
    val includeAudio: Boolean = true
)

data class ExportProgress(
    val currentFrame: Int,
    val totalFrames: Int,
    val statusText: String,
    val elapsedMs: Long,
    val etaMs: Long?
) {
    val fraction: Float
        get() = if (totalFrames <= 0) 0f else (currentFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
}

data class ExportArtifact(
    val file: File,
    val suggestedFileName: String,
    val mimeType: String,
    val formatLabel: String,
    val summaryDetail: String
)
