package com.example.engine

import kotlin.math.floor

data class ShakeOffset(
    val dx: Float,
    val dy: Float,
    val dRotDeg: Float
) {
    companion object {
        val ZERO = ShakeOffset(0f, 0f, 0f)
    }
}

/**
 * Purely deterministic smooth 1D gradient noise & fBm engine for camera/layer impact shake.
 * Zero unseeded randomness: identical (frame, fps, frequency, amplitude, rotation, seed)
 * ALWAYS yields bit-identical offsets across scrubbing, playback, and multi-sample motion blur.
 */
object DeterministicNoise {

    private fun hashGradient1D(latticeIndex: Int, seed: Int): Float {
        var h = latticeIndex * 0x27D4EB2D
        h = h xor (seed * 0x165667B1)
        h = (h xor (h ushr 15)) * 0x85EBCA6B.toInt()
        h = (h xor (h ushr 13)) * 0xC2B2AE35.toInt()
        h = h xor (h ushr 16)
        // Map signed 32-bit hash smoothly into [-1f, 1f]
        val unit = (h and 0x00FFFFFF).toFloat() / 8_388_607.5f - 1f
        return unit.coerceIn(-1f, 1f)
    }

    private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

    /**
     * Smooth C2-continuous 1D gradient noise in [-1f, 1f].
     */
    fun gradientNoise1D(x: Float, seed: Int): Float {
        val x0 = floor(x.toDouble()).toInt()
        val x1 = x0 + 1
        val frac = x - x0.toFloat()
        val u = fade(frac)

        val g0 = hashGradient1D(x0, seed)
        val g1 = hashGradient1D(x1, seed)
        val n0 = g0 * frac
        val n1 = g1 * (frac - 1f)
        // Scale by 2.0 so 1D gradient peak spans roughly [-1, 1]
        return ((n0 + (n1 - n0) * u) * 2.0f).coerceIn(-1f, 1f)
    }

    /**
     * Two-octave smooth fractal Brownian motion for organic handheld / impact shake.
     */
    fun fbm1D(x: Float, seed: Int): Float {
        val oct1 = gradientNoise1D(x, seed)
        val oct2 = gradientNoise1D(x * 2.07f + 13.37f, seed xor 0x51F2A3)
        return ((oct1 * 0.72f + oct2 * 0.28f) / 0.92f).coerceIn(-1f, 1f)
    }

    fun evaluateShake(
        frame: Float,
        fps: Int,
        amplitudePx: Float,
        frequencyHz: Float,
        rotationDeg: Float,
        seed: Int
    ): ShakeOffset {
        val safeAmp = amplitudePx.coerceAtLeast(0f)
        val safeRot = rotationDeg.coerceAtLeast(0f)
        val safeFreq = frequencyHz.coerceAtLeast(0f)
        if (safeFreq <= 0.0001f || (safeAmp <= 0.0001f && safeRot <= 0.0001f)) {
            return ShakeOffset.ZERO
        }
        val timeSec = frame / fps.coerceAtLeast(1).toFloat()
        val phase = timeSec * safeFreq

        val dx = if (safeAmp > 0.0001f) fbm1D(phase, seed * 31 + 17) * safeAmp else 0f
        val dy = if (safeAmp > 0.0001f) fbm1D(phase + 37.19f, seed * 73 + 1013) * safeAmp else 0f
        val dRot = if (safeRot > 0.0001f) fbm1D(phase + 91.43f, seed * 131 + 2741) * safeRot else 0f
        return ShakeOffset(dx = dx, dy = dy, dRotDeg = dRot)
    }
}
