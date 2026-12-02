package com.example.engine

import com.example.model.AnimatableProperty
import com.example.model.CubicBezierEasing
import com.example.model.MotionLayer
import kotlin.math.hypot

data class SpatialWaypoint(
    val frame: Int,
    val x: Float,
    val y: Float,
    val inDx: Float,
    val inDy: Float,
    val outDx: Float,
    val outDy: Float,
    val easingOut: CubicBezierEasing
)

data class SpatialMotionPathData(
    val waypoints: List<SpatialWaypoint>,
    val curvePolylines: List<List<Pair<Float, Float>>>,
    val frameSpeedDots: List<Pair<Float, Float>>
)

/**
 * Evaluates 2D curved spatial cubic-Bezier motion paths parameterized by arc length and driven
 * by the temporal Cubic-Bezier Graph Editor easing, ensuring path geometry and timing velocity
 * remain independently and manually controllable.
 */
object SpatialPathEngine {

    private const val ARC_LUT_STEPS = 48

    fun extractWaypoints(layer: MotionLayer): List<SpatialWaypoint> {
        val xTrack = layer.tracks[AnimatableProperty.POSITION_X].orEmpty()
        val yTrack = layer.tracks[AnimatableProperty.POSITION_Y].orEmpty()
        val frames = (xTrack.map { it.frame } + yTrack.map { it.frame }).distinct().sorted()
        if (frames.isEmpty()) return emptyList()

        val xByFrame = xTrack.associateBy { it.frame }
        val yByFrame = yTrack.associateBy { it.frame }

        return frames.map { f ->
            val xKf = xByFrame[f]
            val yKf = yByFrame[f]
            val xVal = xKf?.value ?: TransformEngine.evaluateScalarProperty(layer, AnimatableProperty.POSITION_X, f.toFloat())
            val yVal = yKf?.value ?: TransformEngine.evaluateScalarProperty(layer, AnimatableProperty.POSITION_Y, f.toFloat())
            SpatialWaypoint(
                frame = f,
                x = xVal,
                y = yVal,
                inDx = xKf?.spatialInTangent ?: 0f,
                inDy = yKf?.spatialInTangent ?: 0f,
                outDx = xKf?.spatialOutTangent ?: 0f,
                outDy = yKf?.spatialOutTangent ?: 0f,
                easingOut = xKf?.easingOut ?: yKf?.easingOut ?: CubicBezierEasing.EASY_EASE
            )
        }
    }

    fun hasCurvedSpatialTangents(layer: MotionLayer): Boolean {
        val xTrack = layer.tracks[AnimatableProperty.POSITION_X].orEmpty()
        val yTrack = layer.tracks[AnimatableProperty.POSITION_Y].orEmpty()
        return xTrack.any { kotlin.math.abs(it.spatialInTangent) > 0.25f || kotlin.math.abs(it.spatialOutTangent) > 0.25f } ||
            yTrack.any { kotlin.math.abs(it.spatialInTangent) > 0.25f || kotlin.math.abs(it.spatialOutTangent) > 0.25f }
    }

    /**
     * Evaluates the layer's local (x, y) position at [frame].
     * When spatial tangents are active on a segment, maps temporal Cubic-Bezier progress [s]
     * onto uniform arc-length distance along the 2D spatial cubic-Bezier curve.
     */
    fun evaluatePosition(layer: MotionLayer, frame: Float): Pair<Float, Float> {
        val waypoints = extractWaypoints(layer)
        if (waypoints.isEmpty()) return layer.x to layer.y
        if (waypoints.size == 1) return waypoints[0].x to waypoints[0].y
        if (frame <= waypoints.first().frame) return waypoints.first().x to waypoints.first().y
        if (frame >= waypoints.last().frame) return waypoints.last().x to waypoints.last().y

        for (i in 0 until waypoints.lastIndex) {
            val w0 = waypoints[i]
            val w1 = waypoints[i + 1]
            if (frame >= w0.frame && frame <= w1.frame) {
                val span = (w1.frame - w0.frame).toFloat()
                if (span <= 0f) return w1.x to w1.y
                val linearT = ((frame - w0.frame) / span).coerceIn(0f, 1f)
                val temporalS = BezierSolver.evaluate(linearT, w0.easingOut)
                return evaluateSegmentAtArcFraction(w0, w1, temporalS)
            }
        }
        return waypoints.last().x to waypoints.last().y
    }

    fun evaluateSegmentAtArcFraction(
        w0: SpatialWaypoint,
        w1: SpatialWaypoint,
        arcFraction: Float
    ): Pair<Float, Float> {
        val hasCurve = hypot(w0.outDx, w0.outDy) > 0.5f || hypot(w1.inDx, w1.inDy) > 0.5f
        if (!hasCurve) {
            return (w0.x + (w1.x - w0.x) * arcFraction) to (w0.y + (w1.y - w0.y) * arcFraction)
        }

        val c1x = w0.x + w0.outDx
        val c1y = w0.y + w0.outDy
        val c2x = w1.x + w1.inDx
        val c2y = w1.y + w1.inDy

        // Support temporal overshoot (arcFraction < 0 or > 1) via tangent extrapolation
        if (arcFraction < 0f) {
            val dirX = if (hypot(w0.outDx, w0.outDy) > 0.5f) w0.outDx * 3f else (w1.x - w0.x)
            val dirY = if (hypot(w0.outDx, w0.outDy) > 0.5f) w0.outDy * 3f else (w1.y - w0.y)
            return (w0.x + dirX * arcFraction) to (w0.y + dirY * arcFraction)
        }
        if (arcFraction > 1f) {
            val over = arcFraction - 1f
            val dirX = if (hypot(w1.inDx, w1.inDy) > 0.5f) -w1.inDx * 3f else (w1.x - w0.x)
            val dirY = if (hypot(w1.inDx, w1.inDy) > 0.5f) -w1.inDy * 3f else (w1.y - w0.y)
            return (w1.x + dirX * over) to (w1.y + dirY * over)
        }

        val cumLengths = FloatArray(ARC_LUT_STEPS + 1)
        var prevX = w0.x
        var prevY = w0.y
        var totalLen = 0f
        for (i in 1..ARC_LUT_STEPS) {
            val u = i.toFloat() / ARC_LUT_STEPS.toFloat()
            val (px, py) = evalCubic2D(w0.x, w0.y, c1x, c1y, c2x, c2y, w1.x, w1.y, u)
            totalLen += hypot(px - prevX, py - prevY)
            cumLengths[i] = totalLen
            prevX = px
            prevY = py
        }
        if (totalLen < 1e-4f) return w0.x to w0.y

        val targetLen = arcFraction * totalLen
        // Binary search LUT for parameter u matching target arc length
        var lo = 0
        var hi = ARC_LUT_STEPS
        while (lo < hi - 1) {
            val mid = (lo + hi) ushr 1
            if (cumLengths[mid] < targetLen) lo = mid else hi = mid
        }
        val segStartLen = cumLengths[lo]
        val segSpanLen = (cumLengths[hi] - segStartLen).coerceAtLeast(1e-5f)
        val localFrac = ((targetLen - segStartLen) / segSpanLen).coerceIn(0f, 1f)
        val u = (lo + localFrac) / ARC_LUT_STEPS.toFloat()
        return evalCubic2D(w0.x, w0.y, c1x, c1y, c2x, c2y, w1.x, w1.y, u)
    }

    fun evalCubic2D(
        p0x: Float, p0y: Float,
        c1x: Float, c1y: Float,
        c2x: Float, c2y: Float,
        p1x: Float, p1y: Float,
        u: Float
    ): Pair<Float, Float> {
        val inv = 1f - u
        val b0 = inv * inv * inv
        val b1 = 3f * inv * inv * u
        val b2 = 3f * inv * u * u
        val b3 = u * u * u
        return (b0 * p0x + b1 * c1x + b2 * c2x + b3 * p1x) to
            (b0 * p0y + b1 * c1y + b2 * c2y + b3 * p1y)
    }

    /**
     * Builds the full visual motion path (smooth curve polylines + exact frame-spaced speed dots)
     * in the layer's parent coordinate space.
     */
    fun buildMotionPathData(layer: MotionLayer): SpatialMotionPathData? {
        val waypoints = extractWaypoints(layer)
        if (waypoints.size < 2) return null

        val polylines = mutableListOf<List<Pair<Float, Float>>>()
        val speedDots = mutableListOf<Pair<Float, Float>>()

        for (i in 0 until waypoints.lastIndex) {
            val w0 = waypoints[i]
            val w1 = waypoints[i + 1]
            val c1x = w0.x + w0.outDx
            val c1y = w0.y + w0.outDy
            val c2x = w1.x + w1.inDx
            val c2y = w1.y + w1.inDy
            val hasCurve = hypot(w0.outDx, w0.outDy) > 0.5f || hypot(w1.inDx, w1.inDy) > 0.5f

            val steps = if (hasCurve) 36 else 2
            val line = (0..steps).map { s ->
                val u = s.toFloat() / steps.toFloat()
                if (hasCurve) {
                    evalCubic2D(w0.x, w0.y, c1x, c1y, c2x, c2y, w1.x, w1.y, u)
                } else {
                    (w0.x + (w1.x - w0.x) * u) to (w0.y + (w1.y - w0.y) * u)
                }
            }
            polylines.add(line)

            val spanFrames = w1.frame - w0.frame
            if (spanFrames > 1) {
                // Sample one speed dot per frame (cap density cleanly for very long spans)
                val step = if (spanFrames > 90) 2 else 1
                var f = w0.frame + step
                while (f < w1.frame) {
                    val linearT = (f - w0.frame).toFloat() / spanFrames.toFloat()
                    val temporalS = BezierSolver.evaluate(linearT, w0.easingOut)
                    speedDots.add(evaluateSegmentAtArcFraction(w0, w1, temporalS))
                    f += step
                }
            }
        }

        return SpatialMotionPathData(
            waypoints = waypoints,
            curvePolylines = polylines,
            frameSpeedDots = speedDots
        )
    }
}
