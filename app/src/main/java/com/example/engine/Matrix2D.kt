package com.example.engine

import android.graphics.Matrix
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Immutable 2D affine transformation matrix:
 * [ a  c  tx ]
 * [ b  d  ty ]
 * [ 0  0  1  ]
 */
data class Matrix2D(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 1f,
    val tx: Float = 0f,
    val ty: Float = 0f
) {
    operator fun times(other: Matrix2D): Matrix2D = Matrix2D(
        a = a * other.a + c * other.b,
        b = b * other.a + d * other.b,
        c = a * other.c + c * other.d,
        d = b * other.c + d * other.d,
        tx = a * other.tx + c * other.ty + tx,
        ty = b * other.tx + d * other.ty + ty
    )

    fun mapPoint(x: Float, y: Float): Pair<Float, Float> =
        (a * x + c * y + tx) to (b * x + d * y + ty)

    fun mapVector(dx: Float, dy: Float): Pair<Float, Float> =
        (a * dx + c * dy) to (b * dx + d * dy)

    fun invert(): Matrix2D? {
        val det = a * d - b * c
        if (kotlin.math.abs(det) < 1e-7f) return null
        val invDet = 1f / det
        return Matrix2D(
            a = d * invDet,
            b = -b * invDet,
            c = -c * invDet,
            d = a * invDet,
            tx = (c * ty - d * tx) * invDet,
            ty = (b * tx - a * ty) * invDet
        )
    }

    fun decomposeRotationDeg(): Float = (atan2(b.toDouble(), a.toDouble()) * 180.0 / PI).toFloat()

    fun decomposeScale(): Pair<Float, Float> {
        val sx = hypot(a.toDouble(), b.toDouble()).toFloat()
        val det = a * d - b * c
        val sySign = if (det < 0f) -1f else 1f
        val sy = hypot(c.toDouble(), d.toDouble()).toFloat() * sySign
        return sx to sy
    }

    fun toAndroidMatrix(): Matrix {
        val m = Matrix()
        m.setValues(
            floatArrayOf(
                a, c, tx,
                b, d, ty,
                0f, 0f, 1f
            )
        )
        return m
    }

    companion object {
        val IDENTITY = Matrix2D()

        fun translate(dx: Float, dy: Float) = Matrix2D(tx = dx, ty = dy)

        fun scale(sx: Float, sy: Float) = Matrix2D(a = sx, d = sy)

        fun rotateDeg(degrees: Float): Matrix2D {
            val rad = degrees * PI / 180.0
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            return Matrix2D(a = cosR, b = sinR, c = -sinR, d = cosR)
        }

        fun trs(x: Float, y: Float, rotationDeg: Float, scaleXFraction: Float, scaleYFraction: Float): Matrix2D =
            translate(x, y) * rotateDeg(rotationDeg) * scale(scaleXFraction, scaleYFraction)
    }
}
