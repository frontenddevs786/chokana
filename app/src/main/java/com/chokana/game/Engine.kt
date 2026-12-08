package com.example.ludo

import androidx.compose.ui.geometry.Offset

// ---------- Constants ----------
// Path per token: HOME(-1) -> 1..15 outer ring (15 = inner-path entry point, exact roll) -> 16..17 inner path -> 18 centre
const val HOME = -1          // token still in its home yard
const val ENTRY = 15         // outer-lap end: the inner-path entry point (exact roll needed to land here)
const val FINAL = 18         // centre cell; 16..17 = the colour's 2-cell inner path
const val TRACK = 16         // outer ring cells (5x5 board)
val DICE_VALUES = listOf(1, 2, 3, 4, 8)
val NAMES = listOf("Yellow", "Blue", "Green", "Red")          // turn order: right, top, left, bottom (anti-clockwise)
val START = intArrayOf(0, 4, 8, 12)                            // outer-ring index of each colour's start box
val SAFE: Set<Int> = START.toSet()                              // highlighted start boxes are safe

fun globalIndex(player: Int, rel: Int) = (START[player] + rel) % TRACK
fun onOuter(pos: Int) = pos in 0..ENTRY

// ---------- State ----------
data class Move(val token: Int, val to: Int)

data class GameState(
    val positions: List<List<Int>> = List(4) { List(4) { HOME } },
    val current: Int = 0,
    val dice: Int? = null,                 // null = waiting for roll
    val legal: List<Move> = emptyList(),
    val ranking: List<Int> = emptyList(),  // player indices, 1st..4th
    val gameOver: Boolean = false,
    val message: String = "Yellow's turn - roll the dice"
)

// ---------- Rules ----------
fun legalMoves(pos: List<Int>, dice: Int): List<Move> {
    val firstHome = pos.indexOf(HOME)
    // Only a 1 brings a token out; with tokens still at home, a 1 is used to enter one.
    if (dice == 1 && firstHome >= 0) return listOf(Move(firstHome, 1))   // lands on the first outer cell after its home box
    return pos.mapIndexedNotNull { i, p ->
        when {
            p == HOME || p >= FINAL -> null
            p < ENTRY -> if (p + dice <= ENTRY) Move(i, p + dice) else null   // exact roll to reach entry
            else -> Move(i, minOf(p + dice, FINAL))                           // any value inside inner paths
        }
    }
}

object Engine {
    fun roll(s: GameState, value: Int = DICE_VALUES.random()): GameState {
        if (s.gameOver || s.dice != null) return s
        val moves = legalMoves(s.positions[s.current], value)
        val who = NAMES[s.current]
        return s.copy(
            dice = value, legal = moves,
            message = if (moves.isEmpty()) "$who rolled $value - no move" else "$who rolled $value - tap a token"
        )
    }

    fun pass(s: GameState): GameState {
        val n = nextPlayer(s.ranking, s.current)
        return s.copy(dice = null, legal = emptyList(), current = n, message = "${NAMES[n]}'s turn - roll the dice")
    }

    fun move(s: GameState, m: Move): GameState {
        val dice = s.dice ?: return s
        if (m !in s.legal) return s
        val p = s.current
        val pos = s.positions.map { it.toMutableList() }
        pos[p][m.token] = m.to

        // Capture: only on outer, non-safe cells. Safe boxes and inner paths are protected.
        var captured = 0
        if (onOuter(m.to)) {
            val g = globalIndex(p, m.to)
            if (g !in SAFE) {
                for (q in 0..3) if (q != p) for (i in 0..3) {
                    val qp = pos[q][i]
                    if (onOuter(qp) && globalIndex(q, qp) == g) { pos[q][i] = HOME; captured++ }
                }
            }
        }

        var ranking = s.ranking
        if (pos[p].all { it == FINAL } && p !in ranking) ranking = ranking + p
        val newPos = pos.map { it.toList() }

        // Three finished -> last player loses automatically, game ends immediately.
        if (ranking.size >= 3) {
            val last = (0..3).first { it !in ranking }
            return s.copy(
                positions = newPos, dice = null, legal = emptyList(),
                ranking = ranking + last, gameOver = true, message = "Game over"
            )
        }

        val extra = (dice == 4 || dice == 8) && p !in ranking   // extra roll, even after a capture
        val next = if (extra) p else nextPlayer(ranking, p)
        val note = buildString {
            if (captured > 0) append("Captured! ")
            append(if (extra) "${NAMES[p]} rolls again" else "${NAMES[next]}'s turn - roll the dice")
        }
        return s.copy(positions = newPos, dice = null, legal = emptyList(), current = next, ranking = ranking, message = note)
    }

    private fun nextPlayer(ranking: List<Int>, from: Int): Int {
        var n = from
        repeat(4) { n = (n + 1) % 4; if (n !in ranking) return n }
        return from
    }
}

// ---------- Board geometry (5x5 grid, cell units) ----------
// Yellow home = right-middle, Blue = top-middle, Green = left-middle, Red = bottom-middle.
val RING: List<Pair<Int, Int>> = listOf(          // anti-clockwise; index 0 = Yellow home box
    4 to 2, 4 to 1, 4 to 0, 3 to 0, 2 to 0, 1 to 0, 0 to 0, 0 to 1,
    0 to 2, 0 to 3, 0 to 4, 1 to 4, 2 to 4, 3 to 4, 4 to 4, 4 to 3
)
val INNER: List<Pair<Int, Int>> = listOf(3 to 3, 3 to 2)   // Yellow's inner path (rotated for the other colours)

/** Rotate a point 90 degrees anti-clockwise on screen (Yellow -> Blue -> Green -> Red) around the board centre. */
fun rot(o: Offset, n: Int): Offset {
    var x = o.x; var y = o.y
    repeat(n) { val nx = y; val ny = 5f - x; x = nx; y = ny }
    return Offset(x, y)
}

fun tokenCenter(p: Int, pos: Int, id: Int): Offset = when {
    pos == HOME -> RING[START[p]].let { Offset(it.first + .5f, it.second + .5f) }
    pos <= ENTRY -> RING[globalIndex(p, pos)].let { Offset(it.first + .5f, it.second + .5f) }
    pos < FINAL -> INNER[pos - 16].let { rot(Offset(it.first + .5f, it.second + .5f), p) }
    else -> rot(Offset(2.8f, 2.5f + (id - 1.5f) * .15f), p)   // inside the colour's triangle in the centre
}

data class TokenDraw(val player: Int, val id: Int, val center: Offset, val radius: Float)

fun layoutTokens(s: GameState): List<TokenDraw> {
    val all = buildList {
        for (p in 0..3) for (i in 0..3) add(Triple(p, i, tokenCenter(p, s.positions[p][i], i)))
    }
    return all.groupBy { it.third }.flatMap { (c, group) ->
        val n = group.size
        group.mapIndexed { k, (p, i, _) ->
            when {
                s.positions[p][i] == FINAL -> TokenDraw(p, i, c, 0.07f)
                n == 1 -> TokenDraw(p, i, c, 0.3f)
                else -> {
                    val a = 2 * Math.PI * k / n + Math.PI / 4
                    TokenDraw(p, i, Offset(c.x + 0.24f * Math.cos(a).toFloat(), c.y + 0.24f * Math.sin(a).toFloat()), 0.18f)
                }
            }
        }
    }
}
