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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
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

data class Setup(val teams: Boolean = false, val count: Int = 4, val size: Int = 5, val captureFirst: Boolean = false)

@Composable
fun App() {
    var screen by remember { mutableStateOf("splash") }
    var setup by remember { mutableStateOf(Setup()) }
    var state by remember { mutableStateOf(GameState()) }
    var confirmLeave by remember { mutableStateOf(false) }
    BackHandler(enabled = screen == "setup" || screen == "game") {
        if (screen == "game" && !state.gameOver) confirmLeave = true else screen = "home"
    }
    if (confirmLeave) LeaveDialog(
        playerColor = PLAYER_COLORS[state.current],
        onStay = { confirmLeave = false },
        onLeave = { confirmLeave = false; screen = "home" }
    )
    when {
        screen == "splash" -> SplashScreen { screen = "home" }
        screen == "home" -> HomeScreen { screen = "setup" }
        screen == "setup" -> SetupScreen(setup, onChange = { setup = it }, onBack = { screen = "home" }) {
            Sounds.start(); state = newGame(setup.count, setup.teams, setup.size, setup.captureFirst); screen = "game"
        }
        state.gameOver -> GameOverScreen(state, onNew = { Sounds.start(); state = newGame(setup.count, setup.teams, setup.size, setup.captureFirst) }, onHome = { screen = "home" })
        else -> GameScreen(state) { state = it }
    }
}

/** Confirmation shown when the player presses back during a game. */
@Composable
fun LeaveDialog(playerColor: Color, onStay: () -> Unit, onLeave: () -> Unit) {
    val pop = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
    Dialog(onDismissRequest = onStay, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 28.dp).fillMaxWidth().scale(pop.value)
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1F3A5F), NAVY, NAVY_DARK)), RoundedCornerShape(28.dp))
                .border(2.dp, GOLD.copy(alpha = .9f), RoundedCornerShape(28.dp))
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // badge with the current player's pawn
            Box(
                Modifier.size(84.dp)
                    .background(Brush.radialGradient(listOf(playerColor.copy(alpha = .35f), Color.White.copy(alpha = .06f))), RoundedCornerShape(42.dp))
                    .border(2.dp, GOLD, RoundedCornerShape(42.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(44.dp, 52.dp)) { drawPawn(playerColor, size.width / 2, size.height / 2, size.height, golden = false) }
            }
            Spacer(Modifier.height(18.dp))
            Text("Leave the game?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(48.dp).height(3.dp).background(GOLD, RoundedCornerShape(2.dp)))
            Spacer(Modifier.height(14.dp))
            Text(
                "Your game in progress will be lost and can't be resumed.",
                color = Color.White.copy(alpha = .75f), fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(26.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onLeave,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.5.dp, Color(0xFFFF6B6B)),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8A80))
                ) { Text("Leave", fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                Button(
                    onClick = onStay,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = NAVY_DARK),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                ) { Text("Keep playing", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
        }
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
            Text("Board size", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            ModeCard("5x5 grid", "Classic board. One inner loop, then the centre.", setup.size == 5, { onChange(setup.copy(size = 5)) })
            Spacer(Modifier.height(12.dp))
            ModeCard("7x7 grid", "Bigger board. Loop the outer track, then two inner loops, then the centre.", setup.size == 7, { onChange(setup.copy(size = 7)) })
            Spacer(Modifier.height(24.dp))
            Text("Game rules", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (setup.captureFirst) Color.White.copy(alpha = .14f) else Color.White.copy(alpha = .06f),
                border = BorderStroke(if (setup.captureFirst) 2.5.dp else 1.dp, if (setup.captureFirst) GOLD else Color.White.copy(alpha = .25f)),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { onChange(setup.copy(captureFirst = !setup.captureFirst)) }
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Capture token first", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "A player can't enter the inner path until one of their tokens has captured an opponent's token. After that, all their tokens can go inside.",
                            color = Color.White.copy(alpha = .7f), fontSize = 14.sp
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = setup.captureFirst, onCheckedChange = { onChange(setup.copy(captureFirst = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = NAVY_DARK, checkedTrackColor = GOLD)
                    )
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
            // Fixed height of exactly two text lines, so the board never moves whether the message is one or two lines long.
            val twoLines = with(LocalDensity.current) { (21.sp * 2).toDp() }
            Box(Modifier.weight(1f).height(twoLines), contentAlignment = Alignment.CenterStart) {
                Text(
                    state.message, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Board(state, anim, onChoose = { q, i -> Sounds.capture(); update(Engine.chooseCapture(state, q, i)) }) { mv ->
            if (anim == null) scope.launch {
                // hop one cell at a time, then apply the move to the game state
                val from = state.positions[state.actor][mv.token]
                val hops = animHops(state.spec, from, mv.to)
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
                    mv.to == state.spec.final -> Sounds.centre()
                    else -> Sounds.hop()
                }
                anim = null
                update(ns)
            }
        }
        Spacer(Modifier.height(16.dp))
        var rolling by remember { mutableStateOf(false) }
        var pending by remember { mutableStateOf(1) }       // the value this roll will land on
        val canTap = state.canRoll && anim == null && !rolling && !state.gameOver
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when {
                    rolling -> "Rolling..."
                    canTap -> "Tap the dice to roll"
                    state.dice != null -> "You rolled ${state.dice}"
                    else -> " "
                },
                fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
            DiceView(
                target = if (rolling) pending else state.lastRoll, color = PLAYER_COLORS[state.current],
                rolling = rolling, enabled = canTap, inviting = canTap
            ) {
                pending = DICE_VALUES.random()       // decided now so the tumbling die lands exactly on it
                rolling = true
                Sounds.roll()
                scope.launch {
                    delay(800)
                    rolling = false
                    update(Engine.roll(state, pending))
                }
            }
        }
        if (innerLocked(state, state.actor)) {
            Spacer(Modifier.height(8.dp))
            Text("🔒 ${NAMES[state.actor]} must capture an opponent's token to enter the inner path", fontSize = 13.sp, color = Color(0xFFB71C1C), textAlign = TextAlign.Center)
        }
        if (state.pending.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Rolled values to use: ${state.pending.joinToString(", ")}", fontSize = 14.sp)
        }
    }
}

/**
 * A tappable 3D die (real cube maths, see [Dice3D]) with shaded faces, pips, a ground shadow and a tumbling roll.
 * [target] is the face that ends up towards the player; the roll animation lands exactly on it. With no target the die keeps its last face.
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
        Modifier.size(170.dp, 150.dp)
            .clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }) { onRoll() }
    ) {
        val w = size.width; val h = size.height
        val sc = w * .19f                                   // half edge of the cube in pixels
        val hop = sin(PI * p.value).toFloat()
        val lift = if (rolling) hop * h * .2f else 0f
        val cx = w / 2; val cy = h * .46f - lift
        val groundY = h * .84f

        // ground: soft glow in the player's colour when it is time to roll, plus the die's shadow
        if (inviting) {
            drawOval(
                Brush.radialGradient(listOf(color.copy(alpha = pulse), Color.Transparent), Offset(cx, groundY), sc * 2.3f),
                Offset(cx - sc * 2.3f, groundY - sc * .7f), Size(sc * 4.6f, sc * 1.4f)
            )
        }
        val shadowW = sc * (1.9f - .5f * hop)
        drawOval(Color.Black.copy(alpha = .30f - .12f * hop), Offset(cx - shadowW, groundY - sc * .32f), Size(shadowW * 2, sc * .64f))
        drawOval(Color.Black.copy(alpha = .18f), Offset(cx - shadowW * .62f, groundY - sc * .2f), Size(shadowW * 1.24f, sc * .4f))

        val m = Dice3D.orientation(prevFace, curFace, p.value.toDouble())
        val dist = 6.0
        fun proj(v: DoubleArray): Offset {                  // cube space -> screen, with mild perspective
            val t = Dice3D.apply(m, v)
            val f = (dist / (dist - t[2])).toFloat()
            return Offset(cx + sc * t[0].toFloat() * f, cy + sc * t[1].toFloat() * f)
        }
        val light = doubleArrayOf(-.45, -.65, .62).let { val l = Math.sqrt(it.sumOf { x -> x * x }); it.map { x -> x / l } }
        val visible = Dice3D.FACES.indices
            .map { it to Dice3D.apply(m, Dice3D.FACES[it].n) }
            .filter { it.second[2] > .01 }
            .sortedBy { it.second[2] }                      // less-facing faces first so the front face overlaps their edges
        for ((fi, nn) in visible) {
            val f = Dice3D.FACES[fi]
            val lit = (nn[0] * light[0] + nn[1] * light[1] + nn[2] * light[2]).coerceAtLeast(0.0).toFloat()
            val b = .66f + .34f * lit
            val faceCol = Color(0xFFFDFCF7).let { Color(it.red * b, it.green * b, it.blue * b) }
            fun corner(sr: Double, sd: Double, k: Double = .88) = proj(DoubleArray(3) { f.n[it] + k * (sr * f.r[it] + sd * f.d[it]) })
            val quad = Path().apply {
                val c0 = corner(-1.0, -1.0); moveTo(c0.x, c0.y)
                listOf(corner(1.0, -1.0), corner(1.0, 1.0), corner(-1.0, 1.0)).forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(quad, faceCol)
            // fat round-joined stroke in the same colour gives the die its rounded, bevelled edges
            drawPath(quad, faceCol, style = Stroke(sc * .24f, join = StrokeJoin.Round))
            drawPath(quad, Color(0f, 0f, 0f, .10f), style = Stroke(sc * .02f, join = StrokeJoin.Round))
            // soft sheen across the top of well-lit faces
            if (lit > .35f) {
                val a = corner(-.9, -.9, .8); val c = corner(.9, .9, .8)
                drawPath(quad, Brush.linearGradient(listOf(Color.White.copy(alpha = .45f * lit), Color.Transparent), a, c))
            }
            // pips
            val big = f.value != 8
            val spread = if (big) .52 else .6
            val rad = if (big) .15 else .115
            val pipCol = if (f.value == 1) color.copy(red = color.red * .85f, green = color.green * .85f, blue = color.blue * .85f) else Color(0xFF15151C)
            for ((pr, pd) in Dice3D.pips(f.value)) {
                val ctr = DoubleArray(3) { f.n[it] + spread * (pr * f.r[it] + pd * f.d[it]) }
                val pts = (0 until 18).map { i ->
                    val ang = 2 * PI * i / 18
                    proj(DoubleArray(3) { ctr[it] + rad * (cos(ang) * f.r[it] + sin(ang) * f.d[it]) })
                }
                val pipPath = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(pipPath, pipCol)
                // small highlight on the lower rim gives each pip a dimple look
                val hl = (0 until 18).map { i ->
                    val ang = 2 * PI * i / 18
                    proj(DoubleArray(3) { ctr[it] + rad * .55 * (cos(ang) * f.r[it] + sin(ang) * f.d[it]) + rad * .22 * f.d[it] })
                }
                val hlPath = Path().apply { moveTo(hl[0].x, hl[0].y); hl.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(hlPath, Color.White.copy(alpha = .10f))
            }
        }
    }
}

@Composable
fun Board(state: GameState, anim: MoveAnim?, onChoose: (Int, Int) -> Unit, onMove: (Move) -> Unit) {
    val sp = state.spec
    val n = sp.n
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).shadow(8.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).pointerInput(state, anim == null) {
            detectTapGestures { tap ->
                if (anim != null) return@detectTapGestures
                if (state.choice.isNotEmpty()) {          // pick which opponent token of a stack to capture
                    val uu = size.width / n.toFloat()
                    val gg = Offset(tap.x / uu, tap.y / uu)
                    val pick = layoutTokens(state).filter { (it.player to it.id) in state.choice }
                        .minByOrNull { (it.center - gg).getDistance() } ?: return@detectTapGestures
                    if ((pick.center - gg).getDistance() <= 0.6f) onChoose(pick.player, pick.id)
                    return@detectTapGestures
                }
                val ids = movableTokens(state)
                if (ids.isEmpty()) return@detectTapGestures
                val u = size.width / n.toFloat()
                val g = Offset(tap.x / u, tap.y / u)
                val best = layoutTokens(state)
                    .filter { it.player == state.actor && it.id in ids }
                    .minByOrNull { (it.center - g).getDistance() } ?: return@detectTapGestures
                if ((best.center - g).getDistance() > 0.6f) return@detectTapGestures
                moveFor(state, best.id)?.let(onMove)
            }
        }
    ) {
        val u = size.width / n.toFloat()
        val ink = Color(0xFF37474F)

        val navy = Color(0xFF1F3A5F)
        val gold = Color(0xFFD4AF37)

        // cells: every cell, outer and inner, uses the same ivory tones
        for (r in 0 until n) for (c in 0 until n) {
            val tone = if ((r + c) % 2 == 0) Color(0xFFFBF8F1) else Color(0xFFF1ECDF)
            drawRect(tone, Offset(c * u, r * u), Size(u, u))
        }

        // home boxes: bevelled colour tile with four recessed token slots
        sp.start.forEachIndexed { p, idx ->
            val (c, r) = sp.ring[idx]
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
            val m = sp.mid.toFloat()
            val q = listOf(Offset(m + 1f, m), Offset(m + 1f, m + 1f), Offset(m + .5f, m + .5f)).map { rot(it, p, n) * u }
            val tri = Path().apply {
                moveTo(q[0].x, q[0].y); lineTo(q[1].x, q[1].y); lineTo(q[2].x, q[2].y); close()
            }
            drawPath(tri, if (p in state.players) PLAYER_COLORS[p] else lerp(PLAYER_COLORS[p], Color(0xFFE6E2D6), .8f))
            drawPath(tri, Color.White, style = Stroke(3f))
        }
        drawRect(navy, Offset(sp.mid * u, sp.mid * u), Size(u, u), style = Stroke(7f))
        drawRect(gold, Offset(sp.mid * u, sp.mid * u), Size(u, u), style = Stroke(2.5f))

        // cell lines: identical thin solid lines on every cell
        for (r in 0 until n) for (c in 0 until n) {
            if (c == sp.mid && r == sp.mid) continue
            drawRect(Color(0xFFC8BDA3), Offset(c * u, r * u), Size(u, u), style = Stroke(2f))
        }


        // tokens (back to front), with a soft shadow; movable ones get a highlight ring
        val ids = if (anim == null) movableTokens(state) else emptySet()
        val laid = layoutTokens(state)
        val moving = anim?.let { a -> laid.firstOrNull { it.player == a.player && it.id == a.token }?.let { animatedDraw(sp, a, it) } }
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
                val (c, r) = sp.ring[sp.start[p]]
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

/** Looping firework bursts drawn behind the winning screen. */
@Composable
fun Fireworks(modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "fireworks").animateFloat(
        0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "fwTime"
    )
    // x, y (fraction of the screen), phase offset, radius (fraction of the width), colour
    val bursts = remember {
        listOf(
            listOf(.20f, .13f, .00f, .20f), listOf(.80f, .11f, .28f, .22f), listOf(.52f, .06f, .55f, .17f),
            listOf(.10f, .36f, .75f, .15f), listOf(.90f, .34f, .42f, .16f), listOf(.35f, .24f, .90f, .14f)
        )
    }
    val palette = listOf(Color(0xFFFFD54F), Color(0xFFFF4DD2), Color(0xFFFF9800), Color(0xFF4FC3F7), Color(0xFF8BFF6A), Color(0xFFFF5252))
    Canvas(modifier) {
        bursts.forEachIndexed { i, b ->
            val f = (t * 3f + b[2]) % 1f                      // 3 bursts per loop, each at its own phase
            if (f < .04f) return@forEachIndexed
            val grow = 1f - (1f - f) * (1f - f)               // ease-out
            val alpha = (1f - f).coerceIn(0f, 1f)
            val r = b[3] * size.width * grow
            val c = Offset(b[0] * size.width, b[1] * size.height)
            val col = palette[(i + (t * 3f + b[2]).toInt()) % palette.size]
            val rays = 22
            for (k in 0 until rays) {
                val a = 2.0 * PI * k / rays
                val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                drawLine(col.copy(alpha = alpha), c + dir * (r * .55f), c + dir * r, strokeWidth = 3.5f, cap = StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = alpha), 3.2f, c + dir * r)
            }
            drawCircle(col.copy(alpha = alpha * .35f), r * .22f, c)
        }
    }
}

private val RESULT_GOLD = Color(0xFFFFC928)

@Composable
fun GameOverScreen(state: GameState, onNew: () -> Unit, onHome: () -> Unit) {
    val n = state.ranking.size
    fun result(i: Int) = when {
        i == 0 -> "Winner"
        i == n - 1 -> "Loser"
        i == 1 -> "Runner-up"
        else -> "Third place"
    }
    // (players shown on the row, result label, rank 1-based)
    val rows: List<Triple<List<Int>, String, Int>> = if (state.teams) {
        val win = (0..1).first { t -> t in state.ranking && t + 2 in state.ranking }
        listOf(listOf(win, win + 2) to "Winner", listOf(1 - win, 3 - win) to "Loser")
            .mapIndexed { i, (pl, r) -> Triple(pl, r, i + 1) }
    } else state.ranking.mapIndexed { i, p -> Triple(listOf(p), result(i), i + 1) }
    val winners = rows.first().first

    Box(Modifier.fillMaxSize().background(BG_BRUSH)) {
        Fireworks(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            // winner crown + pawn(s)
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val cx = size.width / 2
                drawCrown(cx, size.height * .27f, size.height * .72f, 1)
                val h = size.height * .52f
                val gap = h * .95f
                winners.forEachIndexed { k, p ->
                    drawPawn(PLAYER_COLORS[p], cx + (k - (winners.size - 1) / 2f) * gap, size.height * .76f, h, golden = true)
                }
            }
            Text(
                "CHOKANA", color = GOLD, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp,
                style = TextStyle(shadow = Shadow(Color(0xFF5D3A00), Offset(2f, 4f), 6f))
            )
            Spacer(Modifier.height(14.dp))

            // "Congratulations!" ribbon with gold scroll ends
            Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(14.dp).fillMaxHeight(.95f).background(
                    Brush.horizontalGradient(listOf(Color(0xFFFFF176), Color(0xFFFFB300), Color(0xFF8D5B00))), RoundedCornerShape(7.dp)))
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .background(Brush.verticalGradient(listOf(Color(0xFF1E5FB8), Color(0xFF0B2F6B))), RoundedCornerShape(10.dp))
                        .border(2.5.dp, GOLD, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Congratulations!", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = RESULT_GOLD,
                        style = TextStyle(shadow = Shadow(Color(0xFF3E2A00), Offset(2f, 4f), 4f)), maxLines = 1
                    )
                }
                Box(Modifier.width(14.dp).fillMaxHeight(.95f).background(
                    Brush.horizontalGradient(listOf(Color(0xFF8D5B00), Color(0xFFFFB300), Color(0xFFFFF176))), RoundedCornerShape(7.dp)))
            }

            // results panel
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFF123F85), Color(0xFF0A2250))),
                        RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                    .border(2.dp, GOLD.copy(alpha = .85f), RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                rows.forEachIndexed { i, (players, label, rank) ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .12f)))
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                            if (rank == 1) Canvas(Modifier.size(30.dp)) { drawCrown(size.width / 2, size.height / 2, size.width, 1) }
                            else Text("$rank", color = Color.White.copy(alpha = .7f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                        for (p in players) Canvas(Modifier.size(30.dp, 36.dp)) {
                            drawPawn(PLAYER_COLORS[p], size.width / 2, size.height / 2, size.height)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            players.joinToString(" & ") { NAMES[it] }, color = Color.White, fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(label, color = RESULT_GOLD, fontSize = if (rank == 1) 20.sp else 17.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Spacer(Modifier.height(26.dp))

            // Menu / Replay
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for ((text, click) in listOf("Menu" to onHome, "Replay" to onNew)) Button(
                    onClick = click,
                    modifier = Modifier.weight(1f).height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    border = BorderStroke(2.5.dp, GOLD),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0), contentColor = Color.White),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                ) { Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
