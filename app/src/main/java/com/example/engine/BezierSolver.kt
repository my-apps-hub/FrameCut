package com.example.engine

import com.example.model.CubicBezierEasing
import kotlin.math.abs

object BezierSolver {

    private const val NEWTON_ITERATIONS = 8
    private const val NEWTON_MIN_SLOPE = 1e-4f
    private const val SUBDIVISION_PRECISION = 1e-6f
    private const val SUBDIVISION_MAX_ITERATIONS = 16

    /**
     * Evaluates the cubic-bezier easing curve at normalized time t in [0, 1].
     * Supports y1/y2 outside [0, 1] for genuine Overshoot / Anticipation curves.
     */
    fun evaluate(t: Float, easing: CubicBezierEasing): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val x1 = easing.x1.coerceIn(0f, 1f)
        val x2 = easing.x2.coerceIn(0f, 1f)
        if (x1 == easing.y1 && x2 == easing.y2) return t

        val u = solveCurveX(t, x1, x2)
        return sampleCurve(u, easing.y1, easing.y2)
    }

    fun sampleCurve(u: Float, p1: Float, p2: Float): Float {
        // B(u) = ((a*u + b)*u + c)*u
        val c = 3f * p1
        val b = 3f * (p2 - p1) - c
        val a = 1f - c - b
        return ((a * u + b) * u + c) * u
    }

    private fun sampleCurveDerivative(u: Float, p1: Float, p2: Float): Float {
        val c = 3f * p1
        val b = 3f * (p2 - p1) - c
        val a = 1f - c - b
        return (3f * a * u + 2f * b) * u + c
    }

    private fun solveCurveX(targetX: Float, x1: Float, x2: Float): Float {
        var u = targetX
        for (i in 0 until NEWTON_ITERATIONS) {
            val currentX = sampleCurve(u, x1, x2) - targetX
            if (abs(currentX) < SUBDIVISION_PRECISION) return u
            val slope = sampleCurveDerivative(u, x1, x2)
            if (abs(slope) < NEWTON_MIN_SLOPE) break
            u = (u - currentX / slope).coerceIn(0f, 1f)
        }

        // Bisection fallback for steep/flat slopes
        var lo = 0f
        var hi = 1f
        u = targetX
        for (i in 0 until SUBDIVISION_MAX_ITERATIONS) {
            val currentX = sampleCurve(u, x1, x2)
            if (abs(currentX - targetX) < SUBDIVISION_PRECISION) return u
            if (targetX > currentX) lo = u else hi = u
            u = 0.5f * (lo + hi)
        }
        return u
    }

    fun sampleCurvePoints(easing: CubicBezierEasing, steps: Int = 48): List<Pair<Float, Float>> {
        val clampedX1 = easing.x1.coerceIn(0f, 1f)
        val clampedX2 = easing.x2.coerceIn(0f, 1f)
        return (0..steps).map { idx ->
            val u = idx.toFloat() / steps.toFloat()
            sampleCurve(u, clampedX1, clampedX2) to sampleCurve(u, easing.y1, easing.y2)
        }
    }
}
