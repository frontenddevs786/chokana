package com.chokana.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val DIE_BASE = Color(0xFFF7F5EF)      // matte ivory, like the reference photo
private val PIP_RED = Color(0xFFD42027)

private fun shade(c: Color, k: Float) =
    Color((c.red * k).coerceIn(0f, 1f), (c.green * k).coerceIn(0f, 1f), (c.blue * k).coerceIn(0f, 1f), c.alpha)

/**
 * A tappable 3D die (real cube maths, see [Dice3D]): soft rounded cube, pillow-shaded faces, dimpled red pips,
 * a soft ground shadow and a tumbling roll. [target] is the face that ends up towards the player; the roll
 * animation lands exactly on it. With no target the die keeps its last face.
 */
@Composable
fun DiceView(target: Int?, color: Color, rolling: Boolean, enabled: Boolean, inviting: Boolean, onRoll: () -> Unit) {
    var prevFace by remember { mutableStateOf(target ?: 1) }
    var curFace by remember { mutableStateOf(target ?: 1) }
    val p = remember { Animatable(1f) }
    LaunchedEffect(rolling) {
        if (rolling) {
            prevFace = curFace; curFace = target ?: curFace
            p.snapTo(0f)
            p.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(target, rolling) {
        if (!rolling && target != null) { prevFace = target; curFace = target; p.snapTo(1f) }
    }
    val pulse by rememberInfiniteTransition(label = "dicePulse").animateFloat(
        initialValue = .2f, targetValue = .7f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow"
    )
    Canvas(
        Modifier.size(210.dp, 190.dp)
            .clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }) { onRoll() }
    ) {
        val w = size.width; val h = size.height
        val sc = w * .205f                                  // half edge of the cube in pixels
        val hop = sin(PI * p.value).toFloat()
        val lift = if (rolling) hop * h * .18f else 0f
        val cx = w / 2; val cy = h * .45f - lift
        val groundY = h * .84f

        // ground: soft glow in the player's colour when it is time to roll
        if (inviting) {
            scale(1f, .3f, Offset(cx, groundY)) {
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = pulse), Color.Transparent), Offset(cx, groundY), sc * 2.4f),
                    sc * 2.4f, Offset(cx, groundY)
                )
            }
        }
        // soft contact shadow, smaller and lighter while the die is in the air
        val sh = sc * (2.1f - .5f * hop)
        val shC = Offset(cx + sc * .3f, groundY)
        scale(1f, .28f, shC) {
            drawCircle(
                Brush.radialGradient(listOf(Color.Black.copy(alpha = .45f - .2f * hop), Color.Transparent), shC, sh),
                sh, shC
            )
        }

        val m = Dice3D.orientation(prevFace, curFace, p.value.toDouble())
        val dist = 6.0
        fun proj(v: DoubleArray): Offset {                  // cube space -> screen, with mild perspective
            val t = Dice3D.apply(m, v)
            val f = (dist / (dist - t[2])).toFloat()
            return Offset(cx + sc * t[0].toFloat() * f, cy + sc * t[1].toFloat() * f)
        }
        val light = doubleArrayOf(-.5, -.7, .5).let { val l = sqrt(it.sumOf { x -> x * x }); it.map { x -> x / l } }
        val visible = Dice3D.FACES.indices
            .map { it to Dice3D.apply(m, Dice3D.FACES[it].n) }
            .filter { it.second[2] > .01 }
            .sortedBy { it.second[2] }                      // less-facing faces first so the front face overlaps their edges
        for ((fi, nn) in visible) {
            val f = Dice3D.FACES[fi]
            val lit = (nn[0] * light[0] + nn[1] * light[1] + nn[2] * light[2]).coerceAtLeast(0.0).toFloat()
            val b = .62f + .38f * lit
            fun corner(sr: Double, sd: Double, k: Double = .88) = proj(DoubleArray(3) { f.n[it] + k * (sr * f.r[it] + sd * f.d[it]) })
            val quad = Path().apply {
                val c0 = corner(-1.0, -1.0); moveTo(c0.x, c0.y)
                listOf(corner(1.0, -1.0), corner(1.0, 1.0), corner(-1.0, 1.0)).forEach { lineTo(it.x, it.y) }
                close()
            }
            // pillow shading: bright middle, darker towards the edges, so the die looks rounded and soft
            val fc = proj(f.n) + Offset(-sc * .12f * lit, -sc * .18f * lit)
            val body = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to shade(DIE_BASE, b * 1.04f),
                    .55f to shade(DIE_BASE, b * .97f),
                    1f to shade(DIE_BASE, b * .70f)
                ),
                center = fc, radius = sc * 1.6f
            )
            drawPath(quad, body)
            // fat round-joined stroke with the same shading gives rounded, bevelled edges
            drawPath(quad, body, style = Stroke(sc * .26f, join = StrokeJoin.Round))
            // soft sheen on well-lit faces
            if (lit > .3f) {
                val sheen = proj(f.n) + Offset(-sc * .25f, -sc * .3f)
                drawPath(quad, Brush.radialGradient(listOf(Color.White.copy(alpha = .5f * lit), Color.Transparent), sheen, sc * 1.0f))
            }
            // pips: red dimples (foreshortened properly because each is projected from 3D)
            val big = f.value != 8
            val spread = if (big) .52 else .6
            val rad = if (big) .16 else .12
            val pipCol = if (f.value == 1) color else PIP_RED
            for ((pr, pd) in Dice3D.pips(f.value)) {
                val ctr = DoubleArray(3) { f.n[it] + spread * (pr * f.r[it] + pd * f.d[it]) }
                val c2 = proj(ctr)
                val pxR = sc * rad.toFloat()
                val pts = (0 until 24).map { i ->
                    val ang = 2 * PI * i / 24
                    proj(DoubleArray(3) { ctr[it] + rad * (cos(ang) * f.r[it] + sin(ang) * f.d[it]) })
                }
                val pipPath = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                val dent = Brush.linearGradient(
                    listOf(shade(pipCol, .60f), shade(pipCol, 1.10f)),
                    Offset(c2.x - pxR, c2.y - pxR), Offset(c2.x + pxR, c2.y + pxR)
                )
                drawPath(pipPath, dent)
                drawPath(pipPath, Color(0f, 0f, 0f, .30f), style = Stroke(sc * .035f))
                // light catching the lower rim of the dimple
                val hl = (0 until 24).map { i ->
                    val ang = 2 * PI * i / 24
                    proj(DoubleArray(3) { ctr[it] + rad * .5 * (cos(ang) * f.r[it] + sin(ang) * f.d[it]) + rad * .3 * f.d[it] })
                }
                val hlPath = Path().apply { moveTo(hl[0].x, hl[0].y); hl.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(hlPath, Color.White.copy(alpha = .16f))
            }
        }
    }
}
