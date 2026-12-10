package com.chokana.game

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.sin

// Cells use Excel names (A-E columns, 1-5 rows). Yellow home = E3, Blue = C1, Green = A3, Red = C5, centre = C3.
// Yellow path: HOME -> E2(1) ... full outer round ... E4(15) -> E3(16, own home box) -> E2(17)
//   -> inner ring D2(18) C2 B2 B3 B4 C4 D4 D3(25) -> C3(26 = centre)
// Blue, Green and Red follow the same path rotated to their own side.
const val HOME = -1          // token still in its home box
const val OUTER_END = 17     // last outer cell on the path (the cell next to home)
const val FINAL = 26         // centre cell: the only place that needs an exact roll
const val TRACK = 16         // outer ring cells
val DICE_VALUES = listOf(1, 2, 3, 4, 8)
val NAMES = listOf("Yellow", "Blue", "Green", "Red")          // turn order: right, top, left, bottom (anti-clockwise)
val START = intArrayOf(0, 4, 8, 12)                            // outer-ring index of each colour's home box

fun globalIndex(player: Int, rel: Int) = (START[player] + rel) % TRACK

// ---------- State ----------
data class Move(val token: Int, val to: Int)

data class GameState(
    val positions: List<List<Int>> = List(4) { List(4) { HOME } },
    val current: Int = 3,                  // Red (index 3) always starts
    val canRoll: Boolean = true,
    val dice: Int? = null,                 // value being applied right now (player must tap a token)
    val legal: List<Move> = emptyList(),   // moves available for [dice]
    val pending: List<Int> = emptyList(),  // rolled values not used yet (e.g. a 4 rolled before any token is out)
    val extra: Int = 0,                    // extra rolls still owed to the current player
    val lastRoll: Int? = null,
    val ranking: List<Int> = emptyList(),  // player indices, 1st..4th
    val gameOver: Boolean = false,
    val message: String = "Red's turn - roll the dice",
    val players: List<Int> = listOf(0, 1, 2, 3),   // colours in this game (indices into NAMES)
    val teams: Boolean = false,                     // companion mode: Yellow+Green vs Blue+Red
    val choice: List<Pair<Int, Int>> = emptyList(), // (player, token) candidates the mover must pick one of to capture
    val held: Int = 0                               // captures already made in the move waiting for [choice]
) {
    /** Whose tokens move now: normally the current player; a finished companion rolls for their partner. */
    val actor: Int get() = if (teams && current in ranking) (current + 2) % 4 else current
}

/** Single mode: 2 players = Red & Blue, 3 = Red, Yellow & Blue, 4 = all. Companion mode is always 4 players. */
fun newGame(count: Int, teams: Boolean): GameState {
    val pl = if (teams) listOf(0, 1, 2, 3) else when (count) { 2 -> listOf(1, 3); 3 -> listOf(0, 1, 3); else -> listOf(0, 1, 2, 3) }
    return GameState(players = pl, teams = teams)
}

/** Companions: Yellow(0)+Green(2) and Blue(1)+Red(3). */
fun teamOf(p: Int) = p % 2

// ---------- Rules ----------
fun legalMoves(pos: List<Int>, dice: Int): List<Move> {
    val moves = mutableListOf<Move>()
    // only a 1 brings a token out - whichever home token the player taps is the one that moves
    if (dice == 1) pos.forEachIndexed { i, p -> if (p == HOME) moves += Move(i, 1) }
    pos.forEachIndexed { i, p ->
        // Tokens move freely; the only stop is before the centre (exact roll to land on C3).
        if (p != HOME && p < FINAL && p + dice <= FINAL) moves += Move(i, p + dice)
    }
    return moves
}

/** Board cell (col,row) of a token position on the outer ring or inner ring, null for home/centre. */
fun cellOf(p: Int, pos: Int): Pair<Int, Int>? = when {
    pos in 1..OUTER_END -> RING[globalIndex(p, pos)]
    pos in 18 until FINAL -> INNER[pos - 18].let { rotCell(it, p) }
    else -> null
}

fun rotCell(c: Pair<Int, Int>, n: Int): Pair<Int, Int> {
    var x = c.first; var y = c.second
    repeat(n) { val nx = y; val ny = 4 - x; x = nx; y = ny }
    return x to y
}

val SAFE_CELLS: Set<Pair<Int, Int>> by lazy { START.map { RING[it] }.toSet() }   // the four home boxes

object Engine {
    fun roll(s: GameState, value: Int = DICE_VALUES.random()): GameState {
        if (s.gameOver || !s.canRoll) return s
        val extra = s.extra + if (value == 4 || value == 8) 1 else 0
        val ns = s.copy(canRoll = false, pending = s.pending + value, extra = extra, lastRoll = value)
        val o = options(ns)
        val who = NAMES[s.current]
        val tail = if (s.actor != s.current) " for ${NAMES[s.actor]}" else ""
        return if (o != null) ns.copy(dice = o.first, legal = o.second, message = "$who rolled $value$tail - tap a token to move ${o.first}")
        else ns.copy(dice = null, legal = emptyList(), message = "$who rolled $value$tail - no move")
    }

    /** Called after a roll that left nothing to move: roll again if an extra roll is owed, otherwise next player. */
    fun advance(s: GameState): GameState = finish(s)

    fun move(s: GameState, m: Move): GameState {
        val v = s.dice ?: return s
        if (m !in s.legal) return s
        val p = s.actor
        val pos = s.positions.map { it.toMutableList() }
        pos[p][m.token] = m.to

        // Capture rules (outer or inner cells; home boxes and the centre are safe):
        //  - a lone token is captured,
        //  - two tokens of the same player (or the same team in companion mode) in a cell are safe,
        //  - three or more: only one is captured (the mover picks which when two colours share the cell).
        var captured = 0
        var choice: List<Pair<Int, Int>> = emptyList()
        val cell = cellOf(p, m.to)
        if (cell != null && cell !in SAFE_CELLS) {
            val groups = LinkedHashMap<Int, MutableList<Pair<Int, Int>>>()
            for (q in 0..3) if (q != p && !(s.teams && teamOf(q) == teamOf(p))) for (i in 0..3) {
                val qp = pos[q][i]
                if (qp != HOME && cellOf(q, qp) == cell) groups.getOrPut(if (s.teams) teamOf(q) else q) { mutableListOf() }.add(q to i)
            }
            for (g in groups.values) {
                val colours = g.map { it.first }.distinct().size
                when {
                    g.size == 2 -> {}   // a pair (same player, or same team in companion mode) is safe
                    g.size >= 4 && colours > 1 -> {}   // companion mode: 4 team tokens mixing both colours (3+1, 2+2, 1+3) are safe
                    g.size == 1 || colours == 1 -> { pos[g[0].first][g[0].second] = HOME; captured++ }   // lone token, or 3+ of one colour: one is captured
                    // 3 team tokens mixing two colours (2+1, 1+2): the mover picks which one to capture
                    else -> choice = g
                }
            }
        }
        if (choice.isNotEmpty())
            return s.copy(positions = pos.map { it.toList() }, legal = emptyList(), choice = choice, held = captured,
                message = "Tap the opponent token you want to capture")
        return settle(s, pos, v, captured)
    }

    /** The mover picked [q]'s token [i] out of a stack of three or more. */
    fun chooseCapture(s: GameState, q: Int, i: Int): GameState {
        val v = s.dice ?: return s
        if ((q to i) !in s.choice) return s
        val pos = s.positions.map { it.toMutableList() }
        pos[q][i] = HOME
        return settle(s.copy(choice = emptyList(), held = 0), pos, v, s.held + 1)
    }

    /** Everything after the capture step: finishing, game end, bonus 4 per capture, next token or next player. */
    private fun settle(s: GameState, pos: List<MutableList<Int>>, v: Int, captured: Int): GameState {
        val p = s.actor
        var ranking = s.ranking
        if (pos[p].all { it == FINAL } && p !in ranking) ranking = ranking + p
        val newPos = pos.map { it.toList() }

        // single mode: everyone but the last player finishes; companion mode: a team wins when both partners finish
        val over = if (s.teams) (0 in ranking && 2 in ranking) || (1 in ranking && 3 in ranking)
                   else ranking.size >= s.players.size - 1
        if (over) {
            return s.copy(
                positions = newPos, dice = null, legal = emptyList(), pending = emptyList(),
                ranking = ranking + s.players.filter { it !in ranking }, gameOver = true, message = "Game over"
            )
        }

        // every captured token earns the mover a bonus move of 4
        val pending = s.pending.toMutableList().also { it.remove(v); repeat(captured) { _ -> it.add(4) } }
        val ns = s.copy(positions = newPos, pending = pending, ranking = ranking, dice = null, legal = emptyList())
        val note = if (captured > 0) "Captured! Bonus 4 earned. " else ""
        if (p in ranking) return pass(ns).let { it.copy(message = note + it.message) }
        val o = options(ns)
        return if (o != null) ns.copy(dice = o.first, legal = o.second, message = "$note${NAMES[p]}: tap a token to move ${o.first}")
        else finish(ns.copy(pending = emptyList())).let { it.copy(message = note + it.message) }
    }

    /** First stored value (oldest first) that has a legal move. */
    private fun options(s: GameState): Pair<Int, List<Move>>? {
        for (v in s.pending.distinct()) {
            val m = legalMoves(s.positions[s.actor], v)
            if (m.isNotEmpty()) return v to m
        }
        return null
    }

    private fun finish(s: GameState): GameState {
        val p = s.current
        return if (s.extra > 0 && (p !in s.ranking || s.teams))
            s.copy(extra = s.extra - 1, canRoll = true, dice = null, legal = emptyList(), message = "${NAMES[p]} rolls again")
        else pass(s)
    }

    private fun nextPlayer(s: GameState, from: Int): Int {
        for (k in 1..4) { val c = (from + k) % 4; if (c in s.players && (s.teams || c !in s.ranking)) return c }
        return from
    }

    /**
     * Next turn. In companion mode a finished player stays in the rotation: each of their turns one token comes back out
     * of the centre into their home, and once all four are home they roll the dice for their partner.
     */
    private fun pass(s: GameState): GameState {
        var pos = s.positions
        var n = s.current
        var notes = ""
        for (guard in 0 until 40) {
            n = nextPlayer(s, n)
            val i = if (s.teams && n in s.ranking) pos[n].indexOf(FINAL) else -1
            if (i < 0) break
            val who = n
            pos = pos.mapIndexed { q, l -> if (q == who) l.toMutableList().also { it[i] = HOME } else l }
            notes += "${NAMES[n]}'s token comes back home. "
        }
        val helping = s.teams && n in s.ranking
        val turn = if (helping) "${NAMES[n]} rolls for ${NAMES[(n + 2) % 4]} - roll the dice" else "${NAMES[n]}'s turn - roll the dice"
        return s.copy(
            positions = pos, current = n, canRoll = true, dice = null, legal = emptyList(), pending = emptyList(),
            extra = 0, lastRoll = null, choice = emptyList(), held = 0, message = notes + turn
        )
    }
}

// ---------- Token selection helpers ----------
/** Token ids the current player may tap right now. */
fun movableTokens(s: GameState): Set<Int> = if (s.dice == null) emptySet() else s.legal.map { it.token }.toSet()

/** The legal move triggered by tapping token [id] (a home token leaves home itself). */
fun moveFor(s: GameState, id: Int): Move? = s.legal.firstOrNull { it.token == id }

// ---------- Board geometry (5x5 grid, cell units) ----------
// Yellow home = right-middle, Blue = top-middle, Green = left-middle, Red = bottom-middle.
val RING: List<Pair<Int, Int>> = listOf(          // anti-clockwise; index 0 = Yellow home box
    4 to 2, 4 to 1, 4 to 0, 3 to 0, 2 to 0, 1 to 0, 0 to 0, 0 to 1,
    0 to 2, 0 to 3, 0 to 4, 1 to 4, 2 to 4, 3 to 4, 4 to 4, 4 to 3
)
val INNER: List<Pair<Int, Int>> = listOf(         // Yellow: D2 C2 B2 B3 B4 C4 D4 D3 (rotated for the other colours)
    3 to 1, 2 to 1, 1 to 1, 1 to 2, 1 to 3, 2 to 3, 3 to 3, 3 to 2
)

/** Rotate a point 90 degrees anti-clockwise on screen (Yellow -> Blue -> Green -> Red) around the board centre. */
fun rot(o: Offset, n: Int): Offset {
    var x = o.x; var y = o.y
    repeat(n) { val nx = y; val ny = 5f - x; x = nx; y = ny }
    return Offset(x, y)
}

/** [height] is the drawn height of the token in cell units (width = height * 32 / 36). */
data class TokenDraw(val player: Int, val id: Int, val center: Offset, val height: Float, val lift: Float = 0f, val golden: Boolean = false)

/**
 * Lays tokens out so they never spill into neighbouring cells:
 *  - tokens waiting at home keep a fixed 2x2 slot (by id) inside their home box;
 *  - several tokens sharing any other cell are arranged in a neat grid and shrunk to fit;
 *  - finished tokens sit in their colour's triangle in the centre.
 */
fun layoutTokens(s: GameState): List<TokenDraw> {
    val out = mutableListOf<TokenDraw>()
    val byCell = LinkedHashMap<Pair<Int, Int>, MutableList<Pair<Int, Int>>>()   // cell -> (player, id)
    for (p in s.players) {
        val finished = (0..3).filter { s.positions[p][it] == FINAL }
        finished.forEachIndexed { k, id ->
            val c = rot(Offset(2.8f, 2.5f + (k - (finished.size - 1) / 2f) * .12f), p)
            out += TokenDraw(p, id, c, 0.26f)
        }
        for (id in 0..3) {
            val pos = s.positions[p][id]
            if (pos == FINAL) continue
            val cell = if (pos == HOME) RING[START[p]] else (cellOf(p, pos) ?: continue)
            byCell.getOrPut(cell) { mutableListOf() }.add(p to id)
        }
    }
    for ((cell, items) in byCell) {
        val cx = cell.first + .5f
        val cy = cell.second + .5f
        val owner = START.indexOfFirst { RING[it] == cell }
        if (owner >= 0) {
            // Home box: waiting tokens sit in their fixed slot; visitors use the free slots, extras pile in the middle.
            fun slot(id: Int) = Offset(cx + (if (id % 2 == 0) -.22f else .22f), cy + (if (id / 2 == 0) -.22f else .22f))
            val waiting = items.filter { it.first == owner && s.positions[owner][it.second] == HOME }
            val visitors = items - waiting.toSet()
            waiting.forEach { (p, id) -> out += TokenDraw(p, id, slot(id), 0.42f) }
            val free = (0..3).filter { sl -> waiting.none { it.second == sl } }
            visitors.forEachIndexed { k, (p, id) ->
                out += TokenDraw(p, id, if (k < free.size) slot(free[k]) else Offset(cx, cy), 0.42f)
            }
        } else {
            val n = items.size
            val cols = Math.ceil(Math.sqrt(n.toDouble())).toInt()
            val rows = (n + cols - 1) / cols
            val slotW = 0.9f / cols
            val slotH = 0.9f / rows
            val h = minOf(0.66f, slotH * 0.98f, slotW * 36f / 32f * 0.98f)
            items.forEachIndexed { k, (p, id) ->
                val col = k % cols
                val row = k / cols
                val inRow = minOf(cols, n - row * cols)
                val x = cx + (col - (inRow - 1) / 2f) * slotW
                val y = cy + (row - (rows - 1) / 2f) * slotH
                out += TokenDraw(p, id, Offset(x, y), h)
            }
        }
    }
    return out.map { it.copy(golden = readyToGoInside(s.positions[it.player][it.id])) }
}

/** True once a token has finished its outer lap (back at its own home box or beyond) and is heading inside. */
fun readyToGoInside(pos: Int) = pos >= OUTER_END - 1 && pos < FINAL

// ---------- Step-by-step move animation ----------
/** A token hopping from [from] to [to]; [progress] runs 0..hops (one unit per cell). */
data class MoveAnim(val player: Int, val token: Int, val from: Int, val to: Int, val progress: Float = 0f)

fun animHops(from: Int, to: Int) = if (from == HOME) 1 else to - from

private fun stepCenter(p: Int, q: Int, homeSlot: Offset): Offset = when {
    q == HOME -> homeSlot
    q == FINAL -> rot(Offset(2.8f, 2.5f), p)
    else -> cellOf(p, q)!!.let { Offset(it.first + .5f, it.second + .5f) }
}

/** Where the hopping token is drawn right now: cell by cell, with a small jump between cells. */
fun animatedDraw(a: MoveAnim, base: TokenDraw): TokenDraw {
    val seq = if (a.from == HOME) listOf(HOME, 1) else (a.from..a.to).toList()
    val i = a.progress.toInt().coerceIn(0, seq.size - 2)
    val f = (a.progress - i).coerceIn(0f, 1f)
    val c0 = stepCenter(a.player, seq[i], base.center)
    val c1 = stepCenter(a.player, seq[i + 1], base.center)
    val center = Offset(c0.x + (c1.x - c0.x) * f, c0.y + (c1.y - c0.y) * f)
    val full = 0.7f
    val h = when {
        seq[i] == HOME -> base.height + (full - base.height) * f
        seq[i + 1] == FINAL -> full + (0.26f - full) * f
        else -> full
    }
    return base.copy(golden = readyToGoInside(seq[i]) || (f >= .5f && readyToGoInside(seq[i + 1])), center = center, height = h, lift = sin(PI * f).toFloat() * .16f)
}
