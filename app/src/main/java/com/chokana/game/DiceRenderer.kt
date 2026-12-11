package com.chokana.game

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Ray-traces a soft, rounded 3D die into a small bitmap (rounded-box distance field, per-pixel lighting,
 * dimpled pips). Same maths as the cube in [Dice3D]; [render] takes the 3x3 orientation from Dice3D.orientation().
 * No allocation inside the pixel loop, so it is cheap enough to run every frame during a roll.
 */
class DiceRenderer(private val res: Int) {
    // Three bitmaps used in turn: a frame being drawn on screen is never the one being written.
    private val bitmaps = Array(3) { Bitmap.createBitmap(res, res, Bitmap.Config.ARGB_8888) }
    private val images: Array<ImageBitmap> = Array(3) { bitmaps[it].asImageBitmap() }
    private var next = 0

    private val pixels = IntArray(res * res)
    private val sc = res * 0.30                 // pixels per cube half-edge
    private val camZ = 6.0                      // camera distance (mild perspective)
    private val rr = 0.34                       // corner rounding radius: bigger = softer, puffier die
    private val bb = 1.0 - rr
    private val pxs = 1.0 / sc

    private val lx: Double; private val ly: Double; private val lz: Double
    private val hx: Double; private val hy: Double; private val hz: Double

    private val fn = Array(6) { Dice3D.FACES[it].n }
    private val fr = Array(6) { Dice3D.FACES[it].r }
    private val fd = Array(6) { Dice3D.FACES[it].d }
    private val pipCount = IntArray(6)
    private val pipCR = Array(6) { DoubleArray(8) }
    private val pipCD = Array(6) { DoubleArray(8) }
    private val pipRad = DoubleArray(6)

    init {
        val ll = sqrt(0.45 * 0.45 + 0.75 * 0.75 + 0.62 * 0.62)
        lx = -0.45 / ll; ly = -0.75 / ll; lz = 0.62 / ll
        val hl = sqrt(lx * lx + ly * ly + (lz + 1) * (lz + 1))
        hx = lx / hl; hy = ly / hl; hz = (lz + 1) / hl
        for (i in 0 until 6) {
            val f = Dice3D.FACES[i]
            val list = Dice3D.pips(f.value)
            val big = f.value != 8
            val k = if (big) 0.48 else 0.48 * 1.1
            pipRad[i] = if (big) 0.18 else 0.18 * 0.75
            pipCount[i] = list.size
            for ((j, pr) in list.withIndex()) { pipCR[i][j] = k * pr.first; pipCD[i][j] = k * pr.second }
        }
    }

    private fun sdf(x: Double, y: Double, z: Double): Double {
        val qx = abs(x) - bb; val qy = abs(y) - bb; val qz = abs(z) - bb
        val mx = max(qx, 0.0); val my = max(qy, 0.0); val mz = max(qz, 0.0)
        return sqrt(mx * mx + my * my + mz * mz) + min(max(qx, max(qy, qz)), 0.0) - rr
    }

    private fun sgn(v: Double) = if (v < 0.0) -1.0 else 1.0
    private fun byte(v: Double): Int = (min(1.0, max(0.0, v)) * 255.0 + 0.5).toInt()

    /** [m] is the die orientation (cube -> view, row-major 3x3); colours are 0..1. Safe to call off the main thread. */
    fun render(m: DoubleArray, br: Double, bg: Double, bl: Double, pr: Double, pg: Double, pb: Double): ImageBitmap {
        val olx = m[6] * camZ; val oly = m[7] * camZ; val olz = m[8] * camZ
        val oo = olx * olx + oly * oly + olz * olz - 3.2       // bounding sphere radius^2 = 3.2
        val half = res / 2.0
        val inv = 1.0 / (sc * camZ)
        for (y in 0 until res) {
            val dvy0 = (y + 0.5 - half) * inv
            for (x in 0 until res) {
                val o = y * res + x
                val dvx0 = (x + 0.5 - half) * inv
                val il = 1.0 / sqrt(dvx0 * dvx0 + dvy0 * dvy0 + 1.0)
                val dvx = dvx0 * il; val dvy = dvy0 * il; val dvz = -il
                val dlx = m[0] * dvx + m[3] * dvy + m[6] * dvz
                val dly = m[1] * dvx + m[4] * dvy + m[7] * dvz
                val dlz = m[2] * dvx + m[5] * dvy + m[8] * dvz
                val b = dlx * olx + dly * oly + dlz * olz
                val disc = b * b - oo
                if (disc <= 0.0) { pixels[o] = 0; continue }
                val sq = sqrt(disc)
                var t = max(0.0, -b - sq)
                val tEnd = -b + sq
                var dmin = 1e9; var pmx = 0.0; var pmy = 0.0; var pmz = 0.0
                var hit = false
                var step = 0
                while (step < 48 && t <= tEnd) {
                    val px = olx + dlx * t; val py = oly + dly * t; val pz = olz + dlz * t
                    val d = sdf(px, py, pz)
                    if (d < dmin) { dmin = d; pmx = px; pmy = py; pmz = pz }
                    if (d < 0.0015) { hit = true; break }
                    t += d; step++
                }
                if (!hit && dmin * sc > 1.0) { pixels[o] = 0; continue }

                // surface normal of the rounded box (cube space)
                val ax = abs(pmx); val ay = abs(pmy); val az = abs(pmz)
                val qx = max(ax - bb, 0.0); val qy = max(ay - bb, 0.0); val qz = max(az - bb, 0.0)
                val ql = sqrt(qx * qx + qy * qy + qz * qz)
                var nx: Double; var ny: Double; var nz: Double
                if (ql > 1e-6) {
                    nx = sgn(pmx) * qx / ql; ny = sgn(pmy) * qy / ql; nz = sgn(pmz) * qz / ql
                } else if (ax >= ay && ax >= az) { nx = sgn(pmx); ny = 0.0; nz = 0.0 }
                else if (ay >= az) { nx = 0.0; ny = sgn(pmy); nz = 0.0 }
                else { nx = 0.0; ny = 0.0; nz = sgn(pmz) }

                // which face are we on, and are we inside one of its pips?
                var fi = 0; var best = -9.0
                for (i in 0 until 6) {
                    val dt = pmx * fn[i][0] + pmy * fn[i][1] + pmz * fn[i][2]
                    if (dt > best) { best = dt; fi = i }
                }
                var pm = 0.0; var rim = 0.0
                if (best > 0.97) {
                    val rv = fr[fi]; val dv = fd[fi]
                    val sr = pmx * rv[0] + pmy * rv[1] + pmz * rv[2]
                    val sd = pmx * dv[0] + pmy * dv[1] + pmz * dv[2]
                    val rd = pipRad[fi]
                    for (k in 0 until pipCount[fi]) {
                        val cr = pipCR[fi][k]; val cd = pipCD[fi][k]
                        val ddr = sr - cr; val ddd = sd - cd
                        val dist = sqrt(ddr * ddr + ddd * ddd)
                        val cov = ((rd - dist) / (pxs * 1.2) + 0.5).coerceIn(0.0, 1.0)
                        if (cov > pm) pm = cov
                        val ring = (1.0 - abs(dist - rd) / (pxs * 2.2)).coerceIn(0.0, 1.0)
                        if (ring > rim) rim = ring
                        if (dist < rd) {                       // bowl-shaped dent: tilt the normal towards the pip centre
                            val w = (dist / rd).pow(1.5) * 0.9 / rd
                            nx += ((cr - sr) * rv[0] + (cd - sd) * dv[0]) * w
                            ny += ((cr - sr) * rv[1] + (cd - sd) * dv[1]) * w
                            nz += ((cr - sr) * rv[2] + (cd - sd) * dv[2]) * w
                        }
                    }
                    val nl = sqrt(nx * nx + ny * ny + nz * nz)
                    nx /= nl; ny /= nl; nz /= nl
                }

                // lighting in view space
                val nvx = m[0] * nx + m[1] * ny + m[2] * nz
                val nvy = m[3] * nx + m[4] * ny + m[5] * nz
                val nvz = m[6] * nx + m[7] * ny + m[8] * nz
                val diff = max(0.0, nvx * lx + nvy * ly + nvz * lz)
                val amb = 0.40 - 0.10 * nvy
                val spec = max(0.0, nvx * hx + nvy * hy + nvz * hz).pow(28.0) * 0.22 * (1.0 - 0.5 * pm)
                val shade = amb + 0.75 * diff
                val rimK = 1.0 - 0.35 * rim
                val cr0 = (br * (1 - pm) + pr * pm) * rimK
                val cg0 = (bg * (1 - pm) + pg * pm) * rimK
                val cb0 = (bl * (1 - pm) + pb * pm) * rimK
                val a = if (hit) 255 else byte(1.0 - dmin * sc)
                pixels[o] = (a shl 24) or (byte(cr0 * shade + spec) shl 16) or (byte(cg0 * shade + spec) shl 8) or byte(cb0 * shade + spec)
            }
        }
        val i = next; next = (next + 1) % 3
        bitmaps[i].setPixels(pixels, 0, res, 0, 0, res, res)
        return images[i]
    }
}
