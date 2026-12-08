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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
                val u = size.width / 5f
                val g = Offset(tap.x / u, tap.y / u)
                val cur = state.positions[state.current]
                val best = layoutTokens(state)
                    .filter { it.player == state.current }
                    .minByOrNull { (it.center - g).getDistance() } ?: return@detectTapGestures
                if ((best.center - g).getDistance() > 0.6f) return@detectTapGestures
                val move = if (cur[best.id] == HOME) state.legal.firstOrNull { cur[it.token] == HOME }
                           else state.legal.firstOrNull { it.token == best.id }
                move?.let(onMove)
            }
        }
    ) {
        val u = size.width / 5f
        drawRect(Color.White)
        // inner ring / outer ring shading and grid
        for (r in 0..4) for (c in 0..4) {
            val outer = c == 0 || c == 4 || r == 0 || r == 4
            drawRect(if (outer) Color.White else Color(0xFFF0F0F0), Offset(c * u, r * u), Size(u, u))
        }
        // home boxes (safe), one per colour
        START.forEachIndexed { p, idx ->
            val (c, r) = RING[idx]
            drawRect(PLAYER_COLORS[p], Offset(c * u, r * u), Size(u, u))
        }
        // centre: four coloured triangles
        for (p in 0..3) {
            val q = listOf(Offset(3f, 2f), Offset(3f, 3f), Offset(2.5f, 2.5f)).map { rot(it, p) * u }
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(q[0].x, q[0].y); lineTo(q[1].x, q[1].y); lineTo(q[2].x, q[2].y); close()
            }, PLAYER_COLORS[p])
        }
        for (r in 0..4) for (c in 0..4)
            drawRect(Color(0xFFB0BEC5), Offset(c * u, r * u), Size(u, u), style = Stroke(2f))
        // arrows: each colour's first two outer cells, shared inner-ring corners, and each colour's way into the centre
        fun arrow(from: Offset, to: Offset, col: Color) {
            val d = to - from; val len = d.getDistance(); val dir = Offset(d.x / len, d.y / len)
            val perp = Offset(-dir.y, dir.x)
            val tip = (from + dir * .3f) * u; val tail = (from - dir * .3f) * u
            drawLine(col, tail, tip, 6f)
            drawLine(col, tip, tip - (dir * .2f + perp * .15f) * u, 6f)
            drawLine(col, tip, tip - (dir * .2f - perp * .15f) * u, 6f)
        }
        for (p in 0..3) {
            for (pos in 1..2) arrow(tokenCenter(p, pos, 0), tokenCenter(p, pos + 1, 0), PLAYER_COLORS[p])
            arrow(tokenCenter(p, FINAL - 1, 0), Offset(2.5f, 2.5f), PLAYER_COLORS[p])
        }
        for (k in listOf(18, 20, 22, 24)) arrow(tokenCenter(0, k, 0), tokenCenter(0, k + 1, 0), Color.DarkGray)
        // tokens
        val cur = state.positions[state.current]
        val firstHome = cur.indexOf(HOME)
        val movable = state.legal.map { it.token }.toSet()
        layoutTokens(state).sortedBy { it.radius }.forEach { t ->
            drawCircle(PLAYER_COLORS[t.player], t.radius * u, t.center * u)
            drawCircle(Color.Black, t.radius * u, t.center * u, style = Stroke(2f))
            val canMove = t.player == state.current && state.dice != null &&
                ((cur[t.id] == HOME && state.legal.any { it.token == firstHome }) || (cur[t.id] != HOME && t.id in movable))
            if (canMove) drawCircle(Color.Black, (t.radius + .08f) * u, t.center * u, style = Stroke(5f))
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
