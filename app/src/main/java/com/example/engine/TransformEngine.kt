package com.example.engine

import com.example.model.AnimatableProperty
import com.example.model.MotionLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class EvaluatedLayerState(
    val layer: MotionLayer,
    val frame: Float,
    val localX: Float,
    val localY: Float,
    val anchorX: Float,
    val anchorY: Float,
    val localScaleX: Float,
    val localScaleY: Float,
    val localRotation: Float,
    val opacity: Float,
    val tracking: Float,
    val sliceSplitDistance: Float,
    val sliceSlideOffset: Float,
    val shatterProgress: Float,
    val maskX: Float,
    val maskY: Float,
    val maskWidth: Float,
    val maskHeight: Float,
    val maskRotation: Float,
    val maskFeather: Float,
    val glowIntensity: Float,
    val glowRadius: Float,
    val trimStart: Float,
    val trimEnd: Float,
    val trimOffset: Float,
    val shakeAmplitude: Float,
    val shakeRotation: Float,
    val shakeDx: Float,
    val shakeDy: Float,
    val shakeDRot: Float,
    /** Transforms points in parent coordinate space to composition world space. */
    val parentToWorld: Matrix2D,
    /** Transforms points in layer pivot space (0,0 = anchor) to composition world space. Children inherit this. */
    val pivotToWorld: Matrix2D,
    /** Transforms points in layer content space (0,0 = visual center of text/shape) to composition world space. */
    val contentToWorld: Matrix2D
)

data class RectBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

object TransformEngine {

    /**
     * Evaluates a 1D scalar keyframe track without 2D spatial Bezier coupling.
     */
    fun evaluateScalarProperty(layer: MotionLayer, property: AnimatableProperty, frame: Float): Float {
        val keyframes = layer.tracks[property]
        if (keyframes.isNullOrEmpty()) return layer.baseValue(property)
        if (keyframes.size == 1) return keyframes.first().value
        if (frame <= keyframes.first().frame) return keyframes.first().value
        if (frame >= keyframes.last().frame) return keyframes.last().value

        for (i in 0 until keyframes.lastIndex) {
            val k0 = keyframes[i]
            val k1 = keyframes[i + 1]
            if (frame >= k0.frame && frame <= k1.frame) {
                val span = (k1.frame - k0.frame).toFloat()
                if (span <= 0f) return k1.value
                val linearT = ((frame - k0.frame) / span).coerceIn(0f, 1f)
                val easedT = BezierSolver.evaluate(linearT, k0.easingOut)
                return k0.value + (k1.value - k0.value) * easedT
            }
        }
        return keyframes.last().value
    }

    /**
     * Evaluates any animatable property at [frame], routing POSITION_X / POSITION_Y through
     * SpatialPathEngine when curved spatial Bezier tangents are active.
     */
    fun evaluateProperty(layer: MotionLayer, property: AnimatableProperty, frame: Float): Float {
        if ((property == AnimatableProperty.POSITION_X || property == AnimatableProperty.POSITION_Y) &&
            SpatialPathEngine.hasCurvedSpatialTangents(layer)
        ) {
            val (px, py) = SpatialPathEngine.evaluatePosition(layer, frame)
            return if (property == AnimatableProperty.POSITION_X) px else py
        }
        return evaluateScalarProperty(layer, property, frame)
    }

    fun evaluateLayer(
        layer: MotionLayer,
        allLayersById: Map<String, MotionLayer>,
        frame: Float,
        visited: Set<String> = emptySet(),
        fps: Int = 30
    ): EvaluatedLayerState {
        val (localX, localY) = if (SpatialPathEngine.hasCurvedSpatialTangents(layer)) {
            SpatialPathEngine.evaluatePosition(layer, frame)
        } else {
            evaluateScalarProperty(layer, AnimatableProperty.POSITION_X, frame) to
                evaluateScalarProperty(layer, AnimatableProperty.POSITION_Y, frame)
        }

        val localScaleX = evaluateScalarProperty(layer, AnimatableProperty.SCALE_X, frame)
        val localScaleY = evaluateScalarProperty(layer, AnimatableProperty.SCALE_Y, frame)
        val localRotation = evaluateScalarProperty(layer, AnimatableProperty.ROTATION, frame)
        val opacity = evaluateScalarProperty(layer, AnimatableProperty.OPACITY, frame).coerceIn(0f, 100f)
        val tracking = evaluateScalarProperty(layer, AnimatableProperty.TRACKING, frame)
        val sliceSplit = evaluateScalarProperty(layer, AnimatableProperty.SLICE_SPLIT_DISTANCE, frame)
        val sliceSlide = evaluateScalarProperty(layer, AnimatableProperty.SLICE_SLIDE_OFFSET, frame)
        val shatterProgress = evaluateScalarProperty(layer, AnimatableProperty.SHATTER_PROGRESS, frame)

        val maskX = evaluateScalarProperty(layer, AnimatableProperty.MASK_X, frame)
        val maskY = evaluateScalarProperty(layer, AnimatableProperty.MASK_Y, frame)
        val maskWidth = evaluateScalarProperty(layer, AnimatableProperty.MASK_WIDTH, frame).coerceAtLeast(4f)
        val maskHeight = evaluateScalarProperty(layer, AnimatableProperty.MASK_HEIGHT, frame).coerceAtLeast(4f)
        val maskRotation = evaluateScalarProperty(layer, AnimatableProperty.MASK_ROTATION, frame)
        val maskFeather = evaluateScalarProperty(layer, AnimatableProperty.MASK_FEATHER, frame).coerceIn(0f, 80f)

        val glowIntensity = evaluateScalarProperty(layer, AnimatableProperty.GLOW_INTENSITY, frame).coerceIn(0f, 200f)
        val glowRadius = evaluateScalarProperty(layer, AnimatableProperty.GLOW_RADIUS, frame).coerceIn(0f, 80f)
        val trimStart = evaluateScalarProperty(layer, AnimatableProperty.TRIM_START, frame).coerceIn(0f, 100f)
        val trimEnd = evaluateScalarProperty(layer, AnimatableProperty.TRIM_END, frame).coerceIn(0f, 100f)
        val trimOffset = evaluateScalarProperty(layer, AnimatableProperty.TRIM_OFFSET, frame).coerceIn(-360f, 360f)

        val shakeAmplitude = evaluateScalarProperty(layer, AnimatableProperty.SHAKE_AMPLITUDE, frame).coerceIn(0f, 200f)
        val shakeRotation = evaluateScalarProperty(layer, AnimatableProperty.SHAKE_ROTATION, frame).coerceIn(0f, 45f)
        val shakeOffset = if (layer.shakeEffect.enabled) {
            DeterministicNoise.evaluateShake(
                frame = frame,
                fps = fps,
                amplitudePx = shakeAmplitude,
                frequencyHz = layer.shakeEffect.frequency,
                rotationDeg = shakeRotation,
                seed = layer.shakeEffect.seed
            )
        } else {
            ShakeOffset.ZERO
        }

        val localPivotMatrix = Matrix2D.trs(
            x = localX + shakeOffset.dx,
            y = localY + shakeOffset.dy,
            rotationDeg = localRotation + shakeOffset.dRotDeg,
            scaleXFraction = localScaleX / 100f,
            scaleYFraction = localScaleY / 100f
        )

        val parentMatrix = if (layer.parentId != null && layer.parentId !in visited) {
            val parent = allLayersById[layer.parentId]
            if (parent != null) {
                val delayedFrame = (frame - layer.followDelayFrames).coerceAtLeast(0f)
                evaluateLayer(parent, allLayersById, delayedFrame, visited + layer.id, fps = fps).pivotToWorld
            } else {
                Matrix2D.IDENTITY
            }
        } else {
            Matrix2D.IDENTITY
        }

        val pivotToWorld = parentMatrix * localPivotMatrix
        val contentToWorld = pivotToWorld * Matrix2D.translate(-layer.anchorX, -layer.anchorY)

        return EvaluatedLayerState(
            layer = layer,
            frame = frame,
            localX = localX,
            localY = localY,
            anchorX = layer.anchorX,
            anchorY = layer.anchorY,
            localScaleX = localScaleX,
            localScaleY = localScaleY,
            localRotation = localRotation,
            opacity = opacity,
            tracking = tracking,
            sliceSplitDistance = sliceSplit,
            sliceSlideOffset = sliceSlide,
            shatterProgress = shatterProgress,
            maskX = maskX,
            maskY = maskY,
            maskWidth = maskWidth,
            maskHeight = maskHeight,
            maskRotation = maskRotation,
            maskFeather = maskFeather,
            glowIntensity = glowIntensity,
            glowRadius = glowRadius,
            trimStart = trimStart,
            trimEnd = trimEnd,
            trimOffset = trimOffset,
            shakeAmplitude = shakeAmplitude,
            shakeRotation = shakeRotation,
            shakeDx = shakeOffset.dx,
            shakeDy = shakeOffset.dy,
            shakeDRot = shakeOffset.dRotDeg,
            parentToWorld = parentMatrix,
            pivotToWorld = pivotToWorld,
            contentToWorld = contentToWorld
        )
    }

    fun evaluateAll(layers: List<MotionLayer>, frame: Float, fps: Int = 30): Map<String, EvaluatedLayerState> {
        val byId = layers.associateBy { it.id }
        return layers.associate { layer ->
            layer.id to evaluateLayer(layer, byId, frame, fps = fps)
        }
    }

    fun wouldCreateCycle(layerId: String, candidateParentId: String?, allLayersById: Map<String, MotionLayer>): Boolean {
        if (candidateParentId == null) return false
        if (candidateParentId == layerId) return true
        var cursor: String? = candidateParentId
        val seen = mutableSetOf(layerId)
        while (cursor != null) {
            if (!seen.add(cursor)) return true
            cursor = allLayersById[cursor]?.parentId
        }
        return false
    }

    fun computeAnchorMoveCompensation(
        deltaAnchorX: Float,
        deltaAnchorY: Float,
        localRotationDeg: Float,
        localScaleXPercent: Float,
        localScaleYPercent: Float
    ): Pair<Float, Float> {
        val sx = localScaleXPercent / 100f
        val sy = localScaleYPercent / 100f
        val scaledX = deltaAnchorX * sx
        val scaledY = deltaAnchorY * sy
        val rad = localRotationDeg * PI / 180.0
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val dx = cosR * scaledX - sinR * scaledY
        val dy = sinR * scaledX + cosR * scaledY
        return dx to dy
    }

    fun computeLocalTransformForNewParent(
        layer: MotionLayer,
        newParentId: String?,
        allLayersById: Map<String, MotionLayer>,
        frame: Float
    ): LocalTransformValues {
        val currentWorld = evaluateLayer(layer, allLayersById, frame).pivotToWorld
        val newParentWorld = if (newParentId != null) {
            val parent = allLayersById[newParentId]
            if (parent != null) {
                val delayedFrame = (frame - layer.followDelayFrames).coerceAtLeast(0f)
                evaluateLayer(parent, allLayersById, delayedFrame).pivotToWorld
            } else {
                Matrix2D.IDENTITY
            }
        } else {
            Matrix2D.IDENTITY
        }

        val invParent = newParentWorld.invert() ?: Matrix2D.IDENTITY
        val newLocal = invParent * currentWorld
        val (sx, sy) = newLocal.decomposeScale()
        val rot = newLocal.decomposeRotationDeg()
        return LocalTransformValues(
            x = newLocal.tx,
            y = newLocal.ty,
            scaleX = (sx * 100f).coerceIn(1f, 2000f),
            scaleY = (sy * 100f).coerceIn(1f, 2000f),
            rotation = rot
        )
    }

    fun computeWorldAabb(contentHalfWidth: Float, contentHalfHeight: Float, contentToWorld: Matrix2D): RectBounds {
        val corners = listOf(
            contentToWorld.mapPoint(-contentHalfWidth, -contentHalfHeight),
            contentToWorld.mapPoint(contentHalfWidth, -contentHalfHeight),
            contentToWorld.mapPoint(contentHalfWidth, contentHalfHeight),
            contentToWorld.mapPoint(-contentHalfWidth, contentHalfHeight)
        )
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for ((x, y) in corners) {
            if (x < minX) minX = x
            if (y < minY) minY = y
            if (x > maxX) maxX = x
            if (y > maxY) maxY = y
        }
        return RectBounds(minX, minY, maxX, maxY)
    }
}

data class LocalTransformValues(
    val x: Float,
    val y: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotation: Float
)
