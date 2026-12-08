package com.chokana.game

import androidx.compose.ui.geometry.Offset

// ---------- Constants ----------
// Cells use Excel names (A-E columns, 1-5 rows). Yellow home = E3, Blue = C1, Green = A3, Red = C5, centre = C3.
// Yellow path: HOME -> E2(1) ... full outer round ... E4(15) -> E3(16 = entry point, exact roll)
//   -> E2(17) -> inner ring D2(18) C2 B2 B3 B4 C4 D4 D3(25) -> C3(26 = centre, exact roll)
// Blue, Green and Red follow the same path rotated to their own side.
const val HOME = -1          // token still in its home yard
const val ENTRY = 16         // back on its own home box = round complete (exact roll needed to land here)
const val OUTER_END = 17     // last outer cell on the path (the cell next to home, used to step into the inner ring)
const val FINAL = 26         // centre cell (exact roll needed); 18..25 = the 8 inner-ring cells
const val TRACK = 16         // outer ring cells (5x5 board)
val DICE_VALUES = listOf(1, 2, 3, 4, 8)
val NAMES = listOf("Yellow", "Blue", "Green", "Red")          // turn order: right, top, left, bottom (anti-clockwise)
val START = intArrayOf(0, 4, 8, 12)                            // outer-ring index of each colour's start box
val SAFE: Set<Int> = START.toSet()                              // highlighted start boxes are safe

fun globalIndex(player: Int, rel: Int) = (START[player] + rel) % TRACK
fun onOuter(pos: Int) = pos in 1..OUTER_END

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
            p < ENTRY -> if (p + dice <= ENTRY) Move(i, p + dice) else null   // exact roll to land on the home box
            else -> if (p + dice <= FINAL) Move(i, p + dice) else null        // step by step, exact roll into the centre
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
val INNER: List<Pair<Int, Int>> = listOf(                 // Yellow: D2 C2 B2 B3 B4 C4 D4 D3 (rotated for the other colours)
    3 to 1, 2 to 1, 1 to 1, 1 to 2, 1 to 3, 2 to 3, 3 to 3, 3 to 2
)

/** Rotate a point 90 degrees anti-clockwise on screen (Yellow -> Blue -> Green -> Red) around the board centre. */
fun rot(o: Offset, n: Int): Offset {
    var x = o.x; var y = o.y
    repeat(n) { val nx = y; val ny = 5f - x; x = nx; y = ny }
    return Offset(x, y)
}

fun tokenCenter(p: Int, pos: Int, id: Int): Offset = when {
    pos == HOME -> RING[START[p]].let { Offset(it.first + .5f, it.second + .5f) }
    pos <= OUTER_END -> RING[globalIndex(p, pos)].let { Offset(it.first + .5f, it.second + .5f) }
    pos < FINAL -> INNER[pos - 18].let { rot(Offset(it.first + .5f, it.second + .5f), p) }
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
