package com.chokana.game

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure maths for the 3D die (no UI code). Coordinates: x right, y down, z towards the viewer; the cube spans -1..1.
 * Matrices are 3x3, row-major, in a DoubleArray(9).
 */
object Dice3D {
    /** One cube face: outward normal [n], and tangent axes [r] (right) and [d] (down) with r x d = n. */
    class FaceDef(val value: Int, val n: DoubleArray, val r: DoubleArray, val d: DoubleArray)

    // The game's dice values are 1, 2, 3, 4 and 8. A cube has six faces, so 2 appears twice (the bottom face is rarely seen).
    val FACES = listOf(
        FaceDef(1, doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0)),
        FaceDef(8, doubleArrayOf(0.0, 0.0, -1.0), doubleArrayOf(-1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0)),
        FaceDef(2, doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 0.0, -1.0), doubleArrayOf(0.0, 1.0, 0.0)),
        FaceDef(3, doubleArrayOf(-1.0, 0.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(0.0, 1.0, 0.0)),
        FaceDef(4, doubleArrayOf(0.0, -1.0, 0.0), doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0)),
        FaceDef(2, doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 0.0, -1.0))
    )

    /** Pip positions on a face as (right, down) offsets in -1..1 units. */
    fun pips(value: Int): List<Pair<Double, Double>> = when (value) {
        1 -> listOf(0.0 to 0.0)
        2 -> listOf(-1.0 to -1.0, 1.0 to 1.0)
        3 -> listOf(-1.0 to -1.0, 0.0 to 0.0, 1.0 to 1.0)
        4 -> listOf(-1.0 to -1.0, 1.0 to -1.0, -1.0 to 1.0, 1.0 to 1.0)
        else -> listOf(-1.0 to -1.0, 0.0 to -1.0, 1.0 to -1.0, -1.0 to 0.0, 1.0 to 0.0, -1.0 to 1.0, 0.0 to 1.0, 1.0 to 1.0)
    }

    private val IDENT = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    fun mul(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { k ->
        val i = k / 3; val j = k % 3
        a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
    }

    fun transpose(a: DoubleArray) = DoubleArray(9) { k -> a[(k % 3) * 3 + k / 3] }
    fun apply(m: DoubleArray, v: DoubleArray) = DoubleArray(3) { i -> m[i * 3] * v[0] + m[i * 3 + 1] * v[1] + m[i * 3 + 2] * v[2] }

    fun rotX(a: Double): DoubleArray { val c = cos(a); val s = sin(a); return doubleArrayOf(1.0, 0.0, 0.0, 0.0, c, -s, 0.0, s, c) }
    fun rotY(a: Double): DoubleArray { val c = cos(a); val s = sin(a); return doubleArrayOf(c, 0.0, s, 0.0, 1.0, 0.0, -s, 0.0, c) }
    fun rotZ(a: Double): DoubleArray { val c = cos(a); val s = sin(a); return doubleArrayOf(c, -s, 0.0, s, c, 0.0, 0.0, 0.0, 1.0) }

    /** Rotation by [angle] around the unit [axis] (Rodrigues). */
    fun axisAngle(axis: DoubleArray, angle: Double): DoubleArray {
        val c = cos(angle); val s = sin(angle); val t = 1 - c
        val x = axis[0]; val y = axis[1]; val z = axis[2]
        return doubleArrayOf(
            t * x * x + c, t * x * y - s * z, t * x * z + s * y,
            t * x * y + s * z, t * y * y + c, t * y * z - s * x,
            t * x * z - s * y, t * y * z + s * x, t * z * z + c
        )
    }

    /** Orientation that brings the first face showing [value] to face the viewer (rows = r, d, n). */
    fun rest(value: Int): DoubleArray {
        val f = FACES.first { it.value == value }
        return doubleArrayOf(f.r[0], f.r[1], f.r[2], f.d[0], f.d[1], f.d[2], f.n[0], f.n[1], f.n[2])
    }

    /** Fixed viewing tilt so three faces of the cube are visible, as on a die seen from above. */
    val TILT: DoubleArray = mul(rotX(-32.0 * PI / 180), rotY(-34.0 * PI / 180))

    /**
     * Orientation of the die [p] of the way through a roll (0..1). At p = 0 it shows [from], at p = 1 it shows [to]
     * (turned to face the viewer); in between it tumbles through whole extra turns that cancel out at the end.
     */
    fun orientation(from: Int, to: Int, p: Double, tilt: DoubleArray = TILT): DoubleArray {
        val rFrom = rest(from)
        val d = mul(rest(to), transpose(rFrom))                    // rotation taking the old pose to the new one
        val cosA = ((d[0] + d[4] + d[8] - 1) / 2).coerceIn(-1.0, 1.0)
        val a = acos(cosA)
        val axis: DoubleArray = when {
            a < 1e-6 -> doubleArrayOf(0.0, 0.0, 1.0)
            PI - a < 1e-6 -> {                                     // half turn: axis from the symmetric part
                val k = (0..2).maxByOrNull { d[it * 4] }!!
                val v = DoubleArray(3) { i -> (d[i * 3 + k] + if (i == k) 1.0 else 0.0) / 2 }
                val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                DoubleArray(3) { v[it] / len }
            }
            else -> {
                val s2 = 2 * sin(a)
                doubleArrayOf((d[7] - d[5]) / s2, (d[2] - d[6]) / s2, (d[3] - d[1]) / s2)
            }
        }
        val partial = if (a < 1e-6) IDENT else axisAngle(axis, a * p)
        val spin = mul(rotY(p * 3 * 2 * PI), mul(rotX(p * 2 * 2 * PI), rotZ(p * 1 * 2 * PI)))
        return mul(tilt, mul(spin, mul(partial, rFrom)))
    }

    /** Index of the face whose rotated normal points most towards the viewer. */
    fun frontFace(m: DoubleArray): Int = FACES.indices.maxByOrNull { apply(m, FACES[it].n)[2] }!!
}
