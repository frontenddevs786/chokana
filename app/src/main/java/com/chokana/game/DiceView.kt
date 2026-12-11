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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Set to false to always draw a red die (like the reference photo) instead of tinting it with the player's colour. */
private const val TINT_DIE_WITH_PLAYER_COLOR = true
private val REFERENCE_RED = Color(0xFFE53935)

/** How much the die is tilted (degrees) once it has landed. 0 = the rolled face looks straight at the player. */
private const val REST_TILT_DEG = 0.0
/** Extra tilt (degrees) reached mid-roll, so the tumbling die still looks 3D. */
private const val ROLL_TILT_DEG = 32.0

/**
 * A tappable 3D die: a soft rounded cube with dimpled pips, ray-traced by [DiceRenderer], with a soft ground
 * shadow and a tumbling roll. [target] is the face that ends up towards the player; the roll animation lands
 * exactly on it. With no target the die keeps its last face.
 */
@Composable
fun DiceView(target: Int?, color: Color, rolling: Boolean, enabled: Boolean, inviting: Boolean, onRoll: () -> Unit) {
    var prevFace by remember { mutableStateOf(target ?: 1) }
    var curFace by remember { mutableStateOf(target ?: 1) }
    val p = remember { Animatable(1f) }
    val renderer = remember { DiceRenderer(160) }
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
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
    val body = if (TINT_DIE_WITH_PLAYER_COLOR) color else REFERENCE_RED
    // cream pips like the reference; dark pips on a light (yellow) die so they stay readable
    val lum = .299f * body.red + .587f * body.green + .114f * body.blue
    val pip = if (lum > .6f) Color(0xFF4D3314) else Color(0xFFFFF7DB)

    // The die is ray-traced on a background thread, so drawing it never holds up taps or animations.
    // If frames arrive faster than they can be rendered, the in-between ones are skipped.
    val bodyArgb = body.toArgb(); val pipArgb = pip.toArgb()
    LaunchedEffect(bodyArgb, pipArgb) {
        snapshotFlow { Triple(prevFace, curFace, p.value) }
            .conflate()
            .collect { (pf, cf, pv) ->
                shown = withContext(Dispatchers.Default) {
                    val deg = REST_TILT_DEG + ROLL_TILT_DEG * sin(PI * pv)
                    val tilt = Dice3D.mul(Dice3D.rotX(-deg * PI / 180), Dice3D.rotY(-deg * 1.06 * PI / 180))
                    val m = Dice3D.orientation(pf, cf, pv.toDouble(), tilt)
                    renderer.render(
                        m,
                        body.red.toDouble(), body.green.toDouble(), body.blue.toDouble(),
                        pip.red.toDouble(), pip.green.toDouble(), pip.blue.toDouble()
                    )
                }
            }
    }

    Canvas(
        Modifier.size(130.dp, 120.dp)
            .clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }) { onRoll() }
    ) {
        val w = size.width; val h = size.height
        val side = h * .95f                                 // the square the die bitmap is drawn into
        val sc = side * .30f                                // half edge of the cube in pixels
        val hop = sin(PI * p.value).toFloat()
        val lift = if (rolling) hop * h * .12f else 0f
        val cx = w / 2; val cy = h * .46f - lift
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

        // the die itself (the latest frame the background renderer has finished)
        shown?.let { img ->
            drawImage(
                img,
                dstOffset = IntOffset((cx - side / 2).roundToInt(), (cy - side / 2).roundToInt()),
                dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                filterQuality = FilterQuality.High
            )
        }
    }
}
