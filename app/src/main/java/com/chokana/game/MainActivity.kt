package com.example.ludo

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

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
        Text("Ludo", fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Text("4 players · dice 1, 2, 3, 4, 8", Modifier.padding(8.dp))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onPlay) { Text("Start Game") }
    }
}

@Composable
fun GameScreen(state: GameState, update: (GameState) -> Unit) {
    // Auto-pass when there is no legal move; auto-play when there is exactly one option.
    LaunchedEffect(state) {
        if (state.dice != null) {
            if (state.legal.isEmpty()) { delay(1000); update(Engine.pass(state)) }
            else if (state.legal.size == 1) { delay(500); update(Engine.move(state, state.legal[0])) }
        }
    }
    Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(20.dp).background(PLAYER_COLORS[state.current], RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(8.dp))
            Text(state.message, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        Board(state) { update(Engine.move(state, it)) }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).background(PLAYER_COLORS[state.current].copy(alpha = .3f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Text(state.dice?.toString() ?: "?", fontSize = 32.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(16.dp))
            Button(onClick = { update(Engine.roll(state)) }, enabled = state.dice == null) { Text("Roll dice") }
        }
    }
}

@Composable
fun Board(state: GameState, onMove: (Move) -> Unit) {
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(state) {
            detectTapGestures { tap ->
                if (state.dice == null || state.legal.isEmpty()) return@detectTapGestures
                val u = size.width / 15f
                val g = Offset(tap.x / u, tap.y / u)
                val cur = state.positions[state.current]
                val best = layoutTokens(state)
                    .filter { it.player == state.current }
                    .minByOrNull { (it.center - g).getDistance() } ?: return@detectTapGestures
                if ((best.center - g).getDistance() > 0.7f) return@detectTapGestures
                val move = if (cur[best.id] == HOME) state.legal.firstOrNull { cur[it.token] == HOME }
                           else state.legal.firstOrNull { it.token == best.id }
                move?.let(onMove)
            }
        }
    ) {
        val u = size.width / 15f
        fun cell(c: Offset, color: Color) = drawRect(color, Offset((c.x - .5f) * u, (c.y - .5f) * u), Size(u, u))
        fun outline(c: Offset) = drawRect(Color.Gray, Offset((c.x - .5f) * u, (c.y - .5f) * u), Size(u, u), style = Stroke(1.5f))

        drawRect(Color.White)
        for (p in 0..3) {
            // home yard
            val a = rot(Offset(0f, 9f), p); val b = rot(Offset(6f, 15f), p)
            val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
            drawRect(PLAYER_COLORS[p].copy(alpha = .35f), tl * u, Size(6 * u, 6 * u))
            for (i in 0..3) drawCircle(Color.White, u * .45f, rot(YARD[i], p) * u)
            // inner column (51..55)
            for (pos in 51..55) { val c = tokenCenter(p, pos, 0); cell(c, PLAYER_COLORS[p].copy(alpha = .6f)); outline(c) }
            // centre triangle
            val pts = listOf(Offset(6f, 6f), Offset(6f, 9f), Offset(7.5f, 7.5f)).map { rot(it, p) * u }
            drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y); lineTo(pts[2].x, pts[2].y); close() }, PLAYER_COLORS[p])
        }
        // outer ring
        RING.forEachIndexed { i, (c, r) ->
            val ctr = Offset(c + .5f, r + .5f)
            val owner = START.indexOf(i)
            cell(ctr, if (owner >= 0) PLAYER_COLORS[owner] else Color.White)
            outline(ctr)
            if (i in SAFE) drawCircle(Color.DarkGray, u * .22f, ctr * u, style = Stroke(3f))
        }
        // tokens
        val movable = state.legal.map { it.token }.toSet()
        val cur = state.positions[state.current]
        val firstHome = cur.indexOf(HOME)
        layoutTokens(state).sortedBy { it.radius }.forEach { t ->
            drawCircle(PLAYER_COLORS[t.player], t.radius * u, t.center * u)
            drawCircle(Color.Black, t.radius * u, t.center * u, style = Stroke(2f))
            val canMove = t.player == state.current && state.dice != null &&
                ((cur[t.id] == HOME && state.legal.any { it.token == firstHome }) || (cur[t.id] != HOME && t.id in movable))
            if (canMove) drawCircle(Color.Black, (t.radius + .12f) * u, t.center * u, style = Stroke(5f))
        }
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
