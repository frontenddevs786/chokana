package com.chokana.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import android.graphics.Paint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

val PLAYER_COLORS = listOf(Color(0xFFFBC02D), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFE53935))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { App() } } }
    }
}

@Composable
fun App() {
    var screen by remember { mutableStateOf("home") }
    var state by remember { mutableStateOf(GameState()) }
    when {
        screen == "home" -> HomeScreen { state = GameState(); screen = "game" }
        state.gameOver -> GameOverScreen(state, onNew = { state = GameState() }, onHome = { screen = "home" })
        else -> GameScreen(state) { state = it }
    }
}

@Composable
fun HomeScreen(onPlay: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Chokana", fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Text("4 players · dice 1, 2, 3, 4, 8", Modifier.padding(8.dp))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPlay) { Text("Start Game") }
    }
}

@Composable
fun GameScreen(state: GameState, update: (GameState) -> Unit) {
    // Only a roll with no possible move is resolved automatically (after a short pause).
    // Tokens are never moved for the player.
    LaunchedEffect(state) {
        if (!state.canRoll && state.legal.isEmpty() && !state.gameOver) {
            delay(1000)
            update(Engine.advance(state))
        }
    }
    var anim by remember { mutableStateOf<MoveAnim?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth()
                .background(PLAYER_COLORS[state.current].copy(alpha = .18f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(22.dp).background(PLAYER_COLORS[state.current], RoundedCornerShape(11.dp)))
            Spacer(Modifier.width(10.dp))
            Text(state.message, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        Board(state, anim) { mv ->
            if (anim == null) scope.launch {
                // hop one cell at a time, then apply the move to the game state
                val from = state.positions[state.current][mv.token]
                val hops = animHops(from, mv.to)
                val a = Animatable(0f)
                anim = MoveAnim(state.current, mv.token, from, mv.to)
                a.animateTo(hops.toFloat(), tween(hops * 190, easing = LinearEasing)) {
                    anim = anim?.copy(progress = value)
                }
                anim = null
                update(Engine.move(state, mv))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).background(PLAYER_COLORS[state.current].copy(alpha = .3f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Text((state.dice ?: state.lastRoll)?.toString() ?: "?", fontSize = 32.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(16.dp))
            Button(onClick = { update(Engine.roll(state)) }, enabled = state.canRoll && anim == null) { Text("Roll dice") }
        }
        if (state.pending.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Rolled values to use: ${state.pending.joinToString(", ")}", fontSize = 14.sp)
        }
    }
}

@Composable
fun Board(state: GameState, anim: MoveAnim?, onMove: (Move) -> Unit) {
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).pointerInput(state, anim == null) {
            detectTapGestures { tap ->
                if (anim != null) return@detectTapGestures
                val ids = movableTokens(state)
                if (ids.isEmpty()) return@detectTapGestures
                val u = size.width / 5f
                val g = Offset(tap.x / u, tap.y / u)
                val best = layoutTokens(state)
                    .filter { it.player == state.current && it.id in ids }
                    .minByOrNull { (it.center - g).getDistance() } ?: return@detectTapGestures
                if ((best.center - g).getDistance() > 0.6f) return@detectTapGestures
                moveFor(state, best.id)?.let(onMove)
            }
        }
    ) {
        val u = size.width / 5f
        val ink = Color(0xFF37474F)

        val navy = Color(0xFF1F3A5F)
        val gold = Color(0xFFD4AF37)

        // cells: outer track = warm ivory, inner track = cool blue-grey
        for (r in 0..4) for (c in 0..4) {
            val outer = c == 0 || c == 4 || r == 0 || r == 4
            val alt = (r + c) % 2 == 0
            val tone = if (outer) { if (alt) Color(0xFFFBF8F1) else Color(0xFFF1ECDF) }
                       else { if (alt) Color(0xFFCFE0EC) else Color(0xFFC1D5E4) }
            drawRect(tone, Offset(c * u, r * u), Size(u, u))
        }

        // home boxes: bevelled colour tile with four recessed token slots
        START.forEachIndexed { p, idx ->
            val (c, r) = RING[idx]
            val col = PLAYER_COLORS[p]
            val o = Offset(c * u, r * u)
            drawRect(
                Brush.linearGradient(listOf(lerp(col, Color.White, .25f), col, lerp(col, Color.Black, .25f)), o, Offset(o.x + u, o.y + u)),
                o, Size(u, u)
            )
            drawRect(Color.White.copy(alpha = .55f), Offset(o.x + 6f, o.y + 6f), Size(u - 12f, u - 12f), style = Stroke(3f))
            val rad = .19f * u
            for (dy in listOf(-.22f, .22f)) for (dx in listOf(-.22f, .22f)) {
                val centre = Offset((c + .5f + dx) * u, (r + .5f + dy) * u)
                drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = .10f), Color.Black.copy(alpha = .38f)), centre, rad), rad, centre)
                drawCircle(Color.White.copy(alpha = .65f), rad, centre, style = Stroke(2.5f))
            }
        }

        // centre: four coloured triangles inside a gold-trimmed square
        for (p in 0..3) {
            val q = listOf(Offset(3f, 2f), Offset(3f, 3f), Offset(2.5f, 2.5f)).map { rot(it, p) * u }
            val tri = Path().apply {
                moveTo(q[0].x, q[0].y); lineTo(q[1].x, q[1].y); lineTo(q[2].x, q[2].y); close()
            }
            drawPath(tri, PLAYER_COLORS[p])
            drawPath(tri, Color.White, style = Stroke(3f))
        }
        drawRect(navy, Offset(2 * u, 2 * u), Size(u, u), style = Stroke(7f))
        drawRect(gold, Offset(2 * u, 2 * u), Size(u, u), style = Stroke(2.5f))

        // cell lines: outer track thin solid, inner track dashed - clearly different styles
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        for (r in 0..4) for (c in 0..4) {
            val outer = c == 0 || c == 4 || r == 0 || r == 4
            if (outer) drawRect(Color(0xFFC8BDA3), Offset(c * u, r * u), Size(u, u), style = Stroke(2f))
            else if (!(c == 2 && r == 2)) drawRect(Color(0xFF6F93AE), Offset(c * u, r * u), Size(u, u), style = Stroke(2f, pathEffect = dash))
        }

        // inner square: heavy navy border with a gold inlay; board: navy frame with a gold inner line
        drawRect(navy, Offset(u, u), Size(3 * u, 3 * u), style = Stroke(9f))
        drawRect(gold, Offset(u, u), Size(3 * u, 3 * u), style = Stroke(2.5f))
        drawRect(navy, Offset(0f, 0f), size, style = Stroke(18f))
        drawRect(gold, Offset(9f, 9f), Size(size.width - 18f, size.height - 18f), style = Stroke(2.5f))

        // tokens (back to front), with a soft shadow; movable ones get a highlight ring
        val ids = if (anim == null) movableTokens(state) else emptySet()
        val laid = layoutTokens(state)
        val moving = anim?.let { a -> laid.firstOrNull { it.player == a.player && it.id == a.token }?.let { animatedDraw(a, it) } }
        val drawList = laid.filterNot { anim != null && it.player == anim.player && it.id == anim.token }
            .sortedBy { it.center.y } + listOfNotNull(moving)
        drawList.forEach { t ->
            val h = t.height * u
            val cx = t.center.x * u
            val cy = t.center.y * u
            drawPawn(PLAYER_COLORS[t.player], cx, cy, h, t.lift * u)
            if (t.player == state.current && t.id in ids) {
                drawCircle(Color.White, h * .62f, Offset(cx, cy), style = Stroke(6f))
                drawCircle(ink, h * .62f, Offset(cx, cy), style = Stroke(3f))
            }
        }

        // finished players: golden crown with their finishing position over their home box
        state.ranking.forEachIndexed { place, p ->
            if (state.positions[p].all { it == FINAL }) {
                val (c, r) = RING[START[p]]
                drawCrown((c + .5f) * u, (r + .5f) * u, u * .72f, place + 1)
            }
        }
    }
}

/** Draws a pawn centred on (cx, cy), [h] pixels tall. Pure canvas drawing, so it is crisp at every size. */
fun DrawScope.drawPawn(color: Color, cx: Float, groundY: Float, h: Float, lift: Float = 0f) {
    val cy = groundY - lift
    val w = h * .8f
    fun px(x: Float) = cx - w / 2 + x * w
    fun py(y: Float) = cy - h / 2 + y * h
    val dark = lerp(color, Color.Black, .38f)
    val light = lerp(color, Color.White, .5f)
    val rim = Color.White.copy(alpha = .9f)
    val line = (h * .028f).coerceAtLeast(1.2f)

    // ground shadow
    drawOval(Color.Black.copy(alpha = .28f), Offset(px(.06f), py(.84f) + lift), Size(w * .88f, h * .16f))

    // base disc
    val baseTop = Offset(px(.06f), py(.78f)); val baseSize = Size(w * .88f, h * .17f)
    drawOval(rim, baseTop, baseSize, style = Stroke(line * 2f))
    drawOval(Brush.horizontalGradient(listOf(dark, color, light, color, dark), px(.06f), px(.94f)), baseTop, baseSize)

    // body (tapered cone)
    val body = Path().apply {
        moveTo(px(.38f), py(.40f))
        cubicTo(px(.36f), py(.62f), px(.28f), py(.74f), px(.12f), py(.855f))
        lineTo(px(.88f), py(.855f))
        cubicTo(px(.72f), py(.74f), px(.64f), py(.62f), px(.62f), py(.40f))
        close()
    }
    drawPath(body, rim, style = Stroke(line * 2f))
    drawPath(body, Brush.horizontalGradient(listOf(dark, color, light, color, dark), px(.12f), px(.88f)))

    // collar
    val collarTop = Offset(px(.26f), py(.355f)); val collarSize = Size(w * .48f, h * .10f)
    drawOval(rim, collarTop, collarSize, style = Stroke(line * 2f))
    drawOval(Brush.horizontalGradient(listOf(dark, light, color, dark), px(.26f), px(.74f)), collarTop, collarSize)

    // head
    val headC = Offset(px(.5f), py(.24f)); val headR = w * .23f
    drawCircle(rim, headR + line, headC)
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = .95f), light, color, dark),
            Offset(headC.x - headR * .35f, headC.y - headR * .4f), headR * 1.5f),
        headR, headC
    )
    drawCircle(Color.White.copy(alpha = .7f), headR * .22f, Offset(headC.x - headR * .38f, headC.y - headR * .42f))
}

/** Golden crown centred on (cx, cy), [w] wide, with the finishing [place] written on it. */
fun DrawScope.drawCrown(cx: Float, cy: Float, w: Float, place: Int) {
    val h = w * .78f
    fun px(x: Float) = cx - w / 2 + x * w
    fun py(y: Float) = cy - h / 2 + y * h
    val crown = Path().apply {
        moveTo(px(0f), py(1f)); lineTo(px(0f), py(.22f)); lineTo(px(.27f), py(.58f))
        lineTo(px(.5f), py(.05f)); lineTo(px(.73f), py(.58f)); lineTo(px(1f), py(.22f))
        lineTo(px(1f), py(1f)); close()
    }
    drawPath(crown, Color.Black.copy(alpha = .25f), style = Stroke(w * .07f))
    drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFF176), Color(0xFFFFC107), Color(0xFFFF8F00)), py(0f), py(1f)))
    drawPath(crown, Color(0xFF8D5B00), style = Stroke(w * .03f))
    // band and jewels
    drawRect(Color(0xFFFF8F00).copy(alpha = .55f), Offset(px(0f), py(.84f)), Size(w, h * .16f))
    for ((x, y) in listOf(0f to .22f, .5f to .05f, 1f to .22f)) {
        drawCircle(Color(0xFFFFF59D), w * .07f, Offset(px(x), py(y)))
        drawCircle(Color(0xFF8D5B00), w * .07f, Offset(px(x), py(y)), style = Stroke(w * .02f))
    }
    val bc = Offset(cx, py(.64f)); val br = w * .17f
    drawCircle(Color(0xFF5D3A00), br, bc)
    drawCircle(Color(0xFFFFF59D), br, bc, style = Stroke(w * .02f))
    drawIntoCanvas { cv ->
        val paint = Paint().apply {
            isAntiAlias = true; color = android.graphics.Color.WHITE; textSize = br * 1.45f
            textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        cv.nativeCanvas.drawText(place.toString(), bc.x, bc.y + br * .5f, paint)
    }
}

@Composable
fun GameOverScreen(state: GameState, onNew: () -> Unit, onHome: () -> Unit) {
    val labels = listOf("1st Place – Winner", "2nd Place – Runner-up", "3rd Place – Third place", "4th Place – Loser")
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("Game Over", fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        state.ranking.forEachIndexed { i, p ->
            Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).background(PLAYER_COLORS[p], RoundedCornerShape(11.dp)))
                Spacer(Modifier.width(10.dp))
                Text("${labels[i]}: ${NAMES[p]}", fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onNew) { Text("Start New Game") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onHome) { Text("Back to Home") }
    }
}
