package com.example.model

import com.example.R

enum class AspectRatioPreset(val label: String, val compWidth: Int, val compHeight: Int) {
    RATIO_16_9("16:9", 1280, 720),
    RATIO_9_16("9:16", 720, 1280),
    RATIO_1_1("1:1", 1080, 1080)
}

enum class LayerType(val label: String) {
    TEXT("Text"),
    SHAPE("Shape"),
    NULL("Null / Cam")
}

enum class ShapeKind(val label: String) {
    RECTANGLE("Rect"),
    LINE("Line"),
    CIRCLE("Circle")
}

enum class TextDirectionMode(val label: String) {
    AUTO("Auto"),
    RTL("RTL"),
    LTR("LTR")
}

enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class StudioFont(val displayName: String, val fontResId: Int) {
    CAIRO("Cairo", R.font.cairo),
    TAJAWAL("Tajawal", R.font.tajawal),
    ALEXANDRIA("Alexandria", R.font.alexandria),
    MONTSERRAT("Montserrat", R.font.montserrat),
    INTER("Inter", R.font.inter)
}

enum class MaskMode(val label: String) {
    NONE("None"),
    BOX_WIPE("Mask Box"),
    ALPHA_MATTE("Alpha Matte"),
    ALPHA_INVERTED_MATTE("Alpha Inv")
}

enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    ADD("Add"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay")
}

enum class StrokeLineCap(val label: String) {
    BUTT("Butt"),
    ROUND("Round"),
    SQUARE("Square")
}

enum class AnimatableProperty(
    val label: String,
    val shortLabel: String,
    val unit: String,
    val minSuggested: Float,
    val maxSuggested: Float
) {
    POSITION_X("Position X", "Pos X", "px", -1000f, 2280f),
    POSITION_Y("Position Y", "Pos Y", "px", -1000f, 2280f),
    SCALE_X("Scale X", "Scl X", "%", 0f, 400f),
    SCALE_Y("Scale Y", "Scl Y", "%", 0f, 400f),
    ROTATION("Rotation", "Rot", "°", -360f, 360f),
    OPACITY("Opacity", "Opac", "%", 0f, 100f),
    TRACKING("Tracking", "Track", "px", -10f, 60f),
    SLICE_SPLIT_DISTANCE("Slice Split", "Split", "px", 0f, 300f),
    SLICE_SLIDE_OFFSET("Slice Slide", "Slide", "px", -300f, 300f),
    SHATTER_PROGRESS("Shatter %", "Shat", "%", 0f, 100f),
    MASK_X("Mask X", "Msk X", "px", -1000f, 2280f),
    MASK_Y("Mask Y", "Msk Y", "px", -1000f, 2280f),
    MASK_WIDTH("Mask Width", "Msk W", "px", 4f, 2400f),
    MASK_HEIGHT("Mask Height", "Msk H", "px", 4f, 2400f),
    MASK_ROTATION("Mask Rot", "Msk R", "°", -360f, 360f),
    MASK_FEATHER("Mask Feather", "Msk F", "px", 0f, 80f),
    GLOW_INTENSITY("Glow Intensity", "Glw I", "%", 0f, 200f),
    GLOW_RADIUS("Glow Radius", "Glw R", "px", 0f, 80f),
    TRIM_START("Trim Start", "Trm S", "%", 0f, 100f),
    TRIM_END("Trim End", "Trm E", "%", 0f, 100f),
    TRIM_OFFSET("Trim Offset", "Trm O", "°", -360f, 360f),
    SHAKE_AMPLITUDE("Shake Amp", "Shk A", "px", 0f, 200f),
    SHAKE_ROTATION("Shake Rot", "Shk R", "°", 0f, 45f)
}

data class CubicBezierEasing(
    val x1: Float = 0.42f,
    val y1: Float = 0f,
    val x2: Float = 0.58f,
    val y2: Float = 1f
) {
    companion object {
        val LINEAR = CubicBezierEasing(0f, 0f, 1f, 1f)
        val EASY_EASE = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
        val SHARP_EXPO_OUT = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
        val SNAPPY_IN_OUT = CubicBezierEasing(0.85f, 0f, 0.15f, 1f)
        val OVERSHOOT = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

        val PRESETS = listOf(
            "Linear" to LINEAR,
            "Easy Ease" to EASY_EASE,
            "Sharp Expo Out" to SHARP_EXPO_OUT,
            "Snappy In-Out" to SNAPPY_IN_OUT,
            "Overshoot" to OVERSHOOT
        )
    }
}

data class Keyframe(
    val id: String,
    val frame: Int,
    val value: Float,
    val easingOut: CubicBezierEasing = CubicBezierEasing.EASY_EASE,
    /** Spatial Bezier incoming handle offset (used on POSITION_X / POSITION_Y keyframes). */
    val spatialInTangent: Float = 0f,
    /** Spatial Bezier outgoing handle offset (used on POSITION_X / POSITION_Y keyframes). */
    val spatialOutTangent: Float = 0f
)

data class MaskConfig(
    val mode: MaskMode = MaskMode.NONE,
    val invert: Boolean = false,
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 480f,
    val height: Float = 180f,
    val rotation: Float = 0f,
    val feather: Float = 0f,
    val trackMatteLayerId: String? = null
)

data class SliceEffectConfig(
    val enabled: Boolean = false,
    val cutAngleDeg: Float = 18f,
    val cutOffset: Float = 0f,
    val splitDistance: Float = 0f,
    val slideOffset: Float = 0f
)

data class ShatterEffectConfig(
    val enabled: Boolean = false,
    val shardCount: Int = 14,
    val seed: Int = 42,
    val forceAngleDeg: Float = -65f,
    val forceStrength: Float = 220f,
    val gravity: Float = 260f,
    val rotationSpread: Float = 240f,
    val progress: Float = 0f
)

data class GlowEffectConfig(
    val enabled: Boolean = false,
    val intensity: Float = 85f,
    val radius: Float = 22f,
    val useLayerColor: Boolean = true,
    val colorHex: String = "#F59E0B"
)

data class TrimPathConfig(
    val enabled: Boolean = false,
    val start: Float = 0f,
    val end: Float = 100f,
    val offset: Float = 0f
)

data class EchoEffectConfig(
    val enabled: Boolean = false,
    val copies: Int = 0,
    val delayFrames: Float = 2f,
    val decay: Float = 0.65f,
    val useTint: Boolean = false,
    val tintColorHex: String = "#22D3EE"
)

data class ShakeEffectConfig(
    val enabled: Boolean = false,
    val amplitude: Float = 0f,
    val frequency: Float = 8f,
    val rotation: Float = 0f,
    val seed: Int = 17
)

data class TimelineMarker(
    val id: String,
    val frame: Int,
    val label: String = "",
    val colorHex: String = "#22D3EE"
)

data class AudioTrackConfig(
    val uriString: String? = null,
    val displayName: String = "",
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val peaks: List<Float> = emptyList()
) {
    val hasAudio: Boolean get() = !uriString.isNullOrBlank()
}

data class MotionLayer(
    val id: String,
    val name: String,
    val type: LayerType,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val parentId: String? = null,
    val followDelayFrames: Int = 0,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,

    // Base local transform values (used when property has no keyframes)
    val x: Float = 640f,
    val y: Float = 360f,
    val anchorX: Float = 0f,
    val anchorY: Float = 0f,
    val scaleX: Float = 100f,
    val scaleY: Float = 100f,
    val rotation: Float = 0f,
    val opacity: Float = 100f,

    // Text properties
    val text: String = "حركة وإبداع",
    val font: StudioFont = StudioFont.CAIRO,
    val customFontId: String? = null,
    val customFontName: String? = null,
    val fontSize: Float = 76f,
    val fontWeightBold: Boolean = true,
    val textColorHex: String = "#F3F4F6",
    val textDirection: TextDirectionMode = TextDirectionMode.AUTO,
    val textAlign: TextAlignMode = TextAlignMode.CENTER,
    val tracking: Float = 0f,
    val lineHeightMultiplier: Float = 1.25f,

    // Shape properties
    val shapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val shapeWidth: Float = 240f,
    val shapeHeight: Float = 10f,
    val fillEnabled: Boolean = true,
    val fillColorHex: String = "#F59E0B",
    val strokeColorHex: String = "#E6E8EE",
    val strokeWidth: Float = 0f,
    val strokeLineCap: StrokeLineCap = StrokeLineCap.ROUND,
    val cornerRadius: Float = 2f,

    // Interactive Clip / Reveal Mask & Track Matte
    val mask: MaskConfig = MaskConfig(),

    // Offscreen Canvas & Cinematic Pro FX
    val sliceEffect: SliceEffectConfig = SliceEffectConfig(),
    val shatterEffect: ShatterEffectConfig = ShatterEffectConfig(),
    val glowEffect: GlowEffectConfig = GlowEffectConfig(),
    val trimPath: TrimPathConfig = TrimPathConfig(),
    val echoEffect: EchoEffectConfig = EchoEffectConfig(),
    val shakeEffect: ShakeEffectConfig = ShakeEffectConfig(),

    // Keyframe tracks sorted by frame ascending
    val tracks: Map<AnimatableProperty, List<Keyframe>> = emptyMap()
) {
    fun baseValue(property: AnimatableProperty): Float = when (property) {
        AnimatableProperty.POSITION_X -> x
        AnimatableProperty.POSITION_Y -> y
        AnimatableProperty.SCALE_X -> scaleX
        AnimatableProperty.SCALE_Y -> scaleY
        AnimatableProperty.ROTATION -> rotation
        AnimatableProperty.OPACITY -> opacity
        AnimatableProperty.TRACKING -> tracking
        AnimatableProperty.SLICE_SPLIT_DISTANCE -> sliceEffect.splitDistance
        AnimatableProperty.SLICE_SLIDE_OFFSET -> sliceEffect.slideOffset
        AnimatableProperty.SHATTER_PROGRESS -> shatterEffect.progress
        AnimatableProperty.MASK_X -> mask.x
        AnimatableProperty.MASK_Y -> mask.y
        AnimatableProperty.MASK_WIDTH -> mask.width
        AnimatableProperty.MASK_HEIGHT -> mask.height
        AnimatableProperty.MASK_ROTATION -> mask.rotation
        AnimatableProperty.MASK_FEATHER -> mask.feather
        AnimatableProperty.GLOW_INTENSITY -> glowEffect.intensity
        AnimatableProperty.GLOW_RADIUS -> glowEffect.radius
        AnimatableProperty.TRIM_START -> trimPath.start
        AnimatableProperty.TRIM_END -> trimPath.end
        AnimatableProperty.TRIM_OFFSET -> trimPath.offset
        AnimatableProperty.SHAKE_AMPLITUDE -> shakeEffect.amplitude
        AnimatableProperty.SHAKE_ROTATION -> shakeEffect.rotation
    }

    fun withBaseValue(property: AnimatableProperty, value: Float): MotionLayer = when (property) {
        AnimatableProperty.POSITION_X -> copy(x = value)
        AnimatableProperty.POSITION_Y -> copy(y = value)
        AnimatableProperty.SCALE_X -> copy(scaleX = value)
        AnimatableProperty.SCALE_Y -> copy(scaleY = value)
        AnimatableProperty.ROTATION -> copy(rotation = value)
        AnimatableProperty.OPACITY -> copy(opacity = value.coerceIn(0f, 100f))
        AnimatableProperty.TRACKING -> copy(tracking = value)
        AnimatableProperty.SLICE_SPLIT_DISTANCE -> copy(sliceEffect = sliceEffect.copy(splitDistance = value.coerceAtLeast(0f)))
        AnimatableProperty.SLICE_SLIDE_OFFSET -> copy(sliceEffect = sliceEffect.copy(slideOffset = value))
        AnimatableProperty.SHATTER_PROGRESS -> copy(shatterEffect = shatterEffect.copy(progress = value.coerceIn(0f, 100f)))
        AnimatableProperty.MASK_X -> copy(mask = mask.copy(x = value))
        AnimatableProperty.MASK_Y -> copy(mask = mask.copy(y = value))
        AnimatableProperty.MASK_WIDTH -> copy(mask = mask.copy(width = value.coerceAtLeast(4f)))
        AnimatableProperty.MASK_HEIGHT -> copy(mask = mask.copy(height = value.coerceAtLeast(4f)))
        AnimatableProperty.MASK_ROTATION -> copy(mask = mask.copy(rotation = value))
        AnimatableProperty.MASK_FEATHER -> copy(mask = mask.copy(feather = value.coerceIn(0f, 80f)))
        AnimatableProperty.GLOW_INTENSITY -> copy(glowEffect = glowEffect.copy(intensity = value.coerceIn(0f, 200f)))
        AnimatableProperty.GLOW_RADIUS -> copy(glowEffect = glowEffect.copy(radius = value.coerceIn(0f, 80f)))
        AnimatableProperty.TRIM_START -> copy(trimPath = trimPath.copy(start = value.coerceIn(0f, 100f)))
        AnimatableProperty.TRIM_END -> copy(trimPath = trimPath.copy(end = value.coerceIn(0f, 100f)))
        AnimatableProperty.TRIM_OFFSET -> copy(trimPath = trimPath.copy(offset = value.coerceIn(-360f, 360f)))
        AnimatableProperty.SHAKE_AMPLITUDE -> copy(shakeEffect = shakeEffect.copy(amplitude = value.coerceIn(0f, 200f)))
        AnimatableProperty.SHAKE_ROTATION -> copy(shakeEffect = shakeEffect.copy(rotation = value.coerceIn(0f, 45f)))
    }
}

data class CompositionSettings(
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_16_9,
    val fps: Int = 30,
    val durationFrames: Int = 150,
    val backgroundColorHex: String = "#101217"
) {
    val width: Int get() = aspectRatio.compWidth
    val height: Int get() = aspectRatio.compHeight
}

data class StudioProject(
    val schemaVersion: Int = 2,
    val name: String = "Untitled Composition",
    val composition: CompositionSettings = CompositionSettings(),
    // Ordered bottom-to-top in render order (index 0 renders first/bottom, last index renders on top)
    val layers: List<MotionLayer> = emptyList(),
    val audioTrack: AudioTrackConfig = AudioTrackConfig(),
    val markers: List<TimelineMarker> = emptyList()
)
