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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

val PLAYER_COLORS = listOf(Color(0xFFFBC02D), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFE53935))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { App() } } }
    }
}

val NAVY = Color(0xFF14213D)
val NAVY_DARK = Color(0xFF0B132B)
val GOLD = Color(0xFFFFC107)
val BG_BRUSH = Brush.verticalGradient(listOf(Color(0xFF1F3A5F), NAVY, NAVY_DARK))

data class Setup(val teams: Boolean = false, val count: Int = 4)

@Composable
fun App() {
    var screen by remember { mutableStateOf("splash") }
    var setup by remember { mutableStateOf(Setup()) }
    var state by remember { mutableStateOf(GameState()) }
    var confirmLeave by remember { mutableStateOf(false) }
    BackHandler(enabled = screen == "setup" || screen == "game") {
        if (screen == "game" && !state.gameOver) confirmLeave = true else screen = "home"
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Leave the game?") },
        text = { Text("The game in progress will be lost.") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; screen = "home" }) { Text("Leave") } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Stay") } }
    )
    when {
        screen == "splash" -> SplashScreen { screen = "home" }
        screen == "home" -> HomeScreen { screen = "setup" }
        screen == "setup" -> SetupScreen(setup, onChange = { setup = it }, onBack = { screen = "home" }) {
            state = newGame(setup.count, setup.teams); screen = "game"
        }
        state.gameOver -> GameOverScreen(state, onNew = { state = newGame(setup.count, setup.teams) }, onHome = { screen = "home" })
        else -> GameScreen(state) { state = it }
    }
}

/** App icon zooming in and out while the sounds are prepared. */
@Composable
fun SplashScreen(onLoaded: () -> Unit) {
    val icon = ImageBitmap.imageResource(R.drawable.icon_art)
    val pulse = rememberInfiniteTransition(label = "splash")
    val scale by pulse.animateFloat(
        0.78f, 1.14f,
        infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "zoom"
    )
    LaunchedEffect(Unit) {
        val t0 = System.currentTimeMillis()
        withContext(Dispatchers.Default) { Sounds.preload() }
        val left = 2400 - (System.currentTimeMillis() - t0)      // always show a few full zoom cycles
        if (left > 0) delay(left)
        onLoaded()
    }
    Box(Modifier.fillMaxSize().background(BG_BRUSH), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(icon, "Chokana", Modifier.size(150.dp).scale(scale))
            Spacer(Modifier.height(36.dp))
            Text("CHOKANA", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp)
            Spacer(Modifier.height(6.dp))
            Text("Loading…", color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
        }
    }
}

@Composable
fun HomeScreen(onStart: () -> Unit) {
    val t by rememberInfiniteTransition(label = "home").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = androidx.compose.animation.core.LinearEasing)), label = "bob"
    )
    Box(Modifier.fillMaxSize().background(BG_BRUSH)) {
        Column(Modifier.fillMaxSize().padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(190.dp)) {
                val h = size.height * .52f
                val gap = size.width / 4.6f
                val x0 = size.width / 2 - gap * 1.5f
                drawCrown(size.width / 2, size.height * .17f, h * .85f, 1)
                for (p in 0..3) {
                    val lift = max(0f, sin(2 * PI * (t + p * .22f)).toFloat()) * h * .16f
                    drawPawn(PLAYER_COLORS[p], x0 + gap * p, size.height * .70f, h, lift, golden = false)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("CHOKANA", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 8.sp)
            Spacer(Modifier.height(6.dp))
            Text("The classic race to the centre", color = GOLD, fontSize = 16.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(54.dp))
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(30.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = NAVY_DARK),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
            ) { Text("Start New Game", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(18.dp))
            Text("Single or companion mode · 2 to 4 players", color = Color.White.copy(alpha = .6f), fontSize = 13.sp)
        }
    }
}

@Composable
fun ModeCard(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit = {}) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) Color.White.copy(alpha = .14f) else Color.White.copy(alpha = .06f),
        border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) GOLD else Color.White.copy(alpha = .25f)),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(22.dp).clip(RoundedCornerShape(11.dp))
                        .background(if (selected) GOLD else Color.Transparent)
                        .border(2.dp, if (selected) GOLD else Color.White.copy(alpha = .5f), RoundedCornerShape(11.dp))
                )
                Spacer(Modifier.width(12.dp))
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
            if (selected) { Spacer(Modifier.height(14.dp)); content() }
        }
    }
}

@Composable
fun TeamChips(a: Int, b: Int) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .1f)).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        for (p in listOf(a, b))
            Box(Modifier.size(30.dp).background(PLAYER_COLORS[p], RoundedCornerShape(8.dp)).border(2.dp, Color.White, RoundedCornerShape(8.dp)))
    }
}

@Composable
fun SetupScreen(setup: Setup, onChange: (Setup) -> Unit, onBack: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.fillMaxSize().background(BG_BRUSH)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            TextButton(onClick = onBack) { Text("← Back", color = Color.White.copy(alpha = .8f), fontSize = 16.sp) }
            Spacer(Modifier.height(8.dp))
            Text("Choose game mode", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(22.dp))
            ModeCard("Single Mode", "Every player plays for themselves.", !setup.teams, { onChange(setup.copy(teams = false)) }) {
                Text("Number of players", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (n in 2..4) {
                        val sel = setup.count == n
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) GOLD else Color.White.copy(alpha = .12f),
                            modifier = Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                                .clickable { onChange(setup.copy(count = n)) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("$n players", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (sel) NAVY_DARK else Color.White)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            ModeCard("Companion Mode", "4 players in two teams. Partners never capture each other, and a team wins when both partners finish.",
                setup.teams, { onChange(setup.copy(teams = true, count = 4)) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamChips(0, 2)
                    Text("vs", color = Color.White.copy(alpha = .7f))
                    TeamChips(1, 3)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("Red always starts.", color = Color.White.copy(alpha = .6f), fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(29.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = NAVY_DARK)
            ) { Text("Play", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun GameScreen(state: GameState, update: (GameState) -> Unit) {
    // Only a roll with no possible move is resolved automatically (after a short pause).
    // Tokens are never moved for the player.
    LaunchedEffect(state) {
        if (!state.canRoll && state.legal.isEmpty() && state.choice.isEmpty() && !state.gameOver) {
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
        Board(state, anim, onChoose = { q, i -> Sounds.capture(); update(Engine.chooseCapture(state, q, i)) }) { mv ->
            if (anim == null) scope.launch {
                // hop one cell at a time, then apply the move to the game state
                val from = state.positions[state.actor][mv.token]
                val hops = animHops(from, mv.to)
                val a = Animatable(0f)
                anim = MoveAnim(state.actor, mv.token, from, mv.to)
                var last = 0
                Sounds.hop()
                a.animateTo(hops.toFloat(), tween(hops * 190, easing = LinearEasing)) {
                    anim = anim?.copy(progress = value)
                    val st = value.toInt()
                    if (st > last && st < hops) { last = st; Sounds.hop() }
                }
                val ns = Engine.move(state, mv)
                val p = state.actor
                val captured = (0..3).any { q -> q != p && (0..3).any { i -> state.positions[q][i] != HOME && ns.positions[q][i] == HOME } }
                when {
                    captured -> Sounds.capture()
                    mv.to == FINAL -> Sounds.centre()
                    else -> Sounds.hop()
                }
                anim = null
                update(ns)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).background(PLAYER_COLORS[state.current].copy(alpha = .3f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Text((state.dice ?: state.lastRoll)?.toString() ?: "?", fontSize = 32.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(16.dp))
            Button(onClick = { Sounds.roll(); update(Engine.roll(state)) }, enabled = state.canRoll && anim == null) { Text("Roll dice") }
        }
        if (state.pending.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Rolled values to use: ${state.pending.joinToString(", ")}", fontSize = 14.sp)
        }
    }
}

@Composable
fun Board(state: GameState, anim: MoveAnim?, onChoose: (Int, Int) -> Unit, onMove: (Move) -> Unit) {
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).pointerInput(state, anim == null) {
            detectTapGestures { tap ->
                if (anim != null) return@detectTapGestures
                if (state.choice.isNotEmpty()) {          // pick which opponent token of a stack to capture
                    val uu = size.width / 5f
                    val gg = Offset(tap.x / uu, tap.y / uu)
                    val pick = layoutTokens(state).filter { (it.player to it.id) in state.choice }
                        .minByOrNull { (it.center - gg).getDistance() } ?: return@detectTapGestures
                    if ((pick.center - gg).getDistance() <= 0.6f) onChoose(pick.player, pick.id)
                    return@detectTapGestures
                }
                val ids = movableTokens(state)
                if (ids.isEmpty()) return@detectTapGestures
                val u = size.width / 5f
                val g = Offset(tap.x / u, tap.y / u)
                val best = layoutTokens(state)
                    .filter { it.player == state.actor && it.id in ids }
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

        // cells: every cell, outer and inner, uses the same ivory tones
        for (r in 0..4) for (c in 0..4) {
            val tone = if ((r + c) % 2 == 0) Color(0xFFFBF8F1) else Color(0xFFF1ECDF)
            drawRect(tone, Offset(c * u, r * u), Size(u, u))
        }

        // home boxes: bevelled colour tile with four recessed token slots
        START.forEachIndexed { p, idx ->
            val (c, r) = RING[idx]
            val active = p in state.players
            val col = if (active) PLAYER_COLORS[p] else lerp(PLAYER_COLORS[p], Color(0xFFE6E2D6), .8f)
            val o = Offset(c * u, r * u)
            drawRect(
                Brush.linearGradient(listOf(lerp(col, Color.White, .25f), col, lerp(col, Color.Black, .25f)), o, Offset(o.x + u, o.y + u)),
                o, Size(u, u)
            )
            drawRect(Color.White.copy(alpha = .55f), Offset(o.x + 6f, o.y + 6f), Size(u - 12f, u - 12f), style = Stroke(3f))
            val rad = .19f * u
            if (active) for (dy in listOf(-.22f, .22f)) for (dx in listOf(-.22f, .22f)) {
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
            drawPath(tri, if (p in state.players) PLAYER_COLORS[p] else lerp(PLAYER_COLORS[p], Color(0xFFE6E2D6), .8f))
            drawPath(tri, Color.White, style = Stroke(3f))
        }
        drawRect(navy, Offset(2 * u, 2 * u), Size(u, u), style = Stroke(7f))
        drawRect(gold, Offset(2 * u, 2 * u), Size(u, u), style = Stroke(2.5f))

        // cell lines: identical thin solid lines on every cell
        for (r in 0..4) for (c in 0..4) {
            if (c == 2 && r == 2) continue
            drawRect(Color(0xFFC8BDA3), Offset(c * u, r * u), Size(u, u), style = Stroke(2f))
        }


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
            drawPawn(PLAYER_COLORS[t.player], cx, cy, h, t.lift * u, t.golden)
            if ((t.player to t.id) in state.choice) {
                drawCircle(Color.White, h * .62f, Offset(cx, cy), style = Stroke(7f))
                drawCircle(Color(0xFFD32F2F), h * .62f, Offset(cx, cy), style = Stroke(4f))
            }
            if (t.player == state.actor && t.id in ids) {
                drawCircle(Color.White, h * .62f, Offset(cx, cy), style = Stroke(6f))
                drawCircle(ink, h * .62f, Offset(cx, cy), style = Stroke(3f))
            }
        }

        // finished players: golden crown with their finishing position over their home box
        state.ranking.forEachIndexed { place, p ->
            if (p in state.players) {
                val (c, r) = RING[START[p]]
                if (state.positions[p].any { it == HOME }) drawCrown((c + .5f) * u, (r + .14f) * u, u * .34f, place + 1)   // tokens back home: small crown on top
                else drawCrown((c + .5f) * u, (r + .5f) * u, u * .72f, place + 1)
            }
        }
    }
}

/** Draws a pawn centred on (cx, cy), [h] pixels tall. Pure canvas drawing, so it is crisp at every size. */
fun DrawScope.drawPawn(color: Color, cx: Float, groundY: Float, h: Float, lift: Float = 0f, golden: Boolean = false) {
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

    // head (turns golden once the token has finished its outer lap)
    val headBase = if (golden) Color(0xFFFFC107) else color
    val headLight = if (golden) Color(0xFFFFF59D) else light
    val headDark = if (golden) Color(0xFFB77900) else dark
    val headC = Offset(px(.5f), py(.24f)); val headR = w * .23f
    drawCircle(if (golden) Color(0xFF8D5B00) else rim, headR + line, headC)
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = .95f), headLight, headBase, headDark),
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
    val n = state.ranking.size
    fun label(i: Int) = when {
        i == 0 -> "1st Place – Winner"
        i == n - 1 -> "${i + 1}${if (i == 1) "nd" else if (i == 2) "rd" else "th"} Place – Loser"
        i == 1 -> "2nd Place – Runner-up"
        else -> "3rd Place – Third place"
    }
    Box(Modifier.fillMaxSize().background(BG_BRUSH)) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Game Over", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(22.dp))
            if (state.teams) {
                val win = (0..1).first { t -> t in state.ranking && t + 2 in state.ranking }
                val teamLine = { t: Int -> "${NAMES[t]} & ${NAMES[t + 2]}" }
                val (a, b) = if (win == 0) 0 to 1 else 1 to 0
                for ((t, title) in listOf(a to "Winner team", b to "Runner-up team")) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (p in listOf(t, t + 2)) {
                            Box(Modifier.size(22.dp).background(PLAYER_COLORS[p], RoundedCornerShape(11.dp)).border(1.5.dp, Color.White, RoundedCornerShape(11.dp)))
                            Spacer(Modifier.width(6.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("$title: ${teamLine(t)}", color = Color.White, fontSize = 18.sp)
                    }
                }
            } else {
                state.ranking.forEachIndexed { i, p ->
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).background(PLAYER_COLORS[p], RoundedCornerShape(11.dp)).border(1.5.dp, Color.White, RoundedCornerShape(11.dp)))
                        Spacer(Modifier.width(10.dp))
                        Text("${label(i)}: ${NAMES[p]}", color = Color.White, fontSize = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
            Button(
                onClick = onNew, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = NAVY_DARK)
            ) { Text("Start New Game", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onHome, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(27.dp),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = .6f))
            ) { Text("Back to Home", color = Color.White, fontSize = 18.sp) }
        }
    }
}
