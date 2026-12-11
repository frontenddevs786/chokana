package com.chokana.game

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.sin

// Cells use Excel names (A.. columns, 1.. rows). The board is either 5x5 or 7x7.
// 5x5 yellow path: HOME -> E2(1) ... full outer round ... E4(15) -> E3(16, own home box) -> E2(17)
//   -> inner ring D2(18) C2 B2 B3 B4 C4 D4 D3(25) -> C3(26 = centre)
// 7x7 yellow path: HOME -> G3(1) ... full outer round ... G5(23) -> G4(24, own home box) -> G3(25) -> G2(26)
//   -> ring 2: F2 E2 D2 C2 B2 B3 B4 B5 B6 C6 D6 E6 F6 F5 F4 F3 (full loop, 16 cells)
//   -> ring 3: E3 D3 C3 C4 C5 D5 E5 E4 (full loop, 8 cells) -> D4 (centre)
// Blue, Green and Red follow the same path rotated to their own side.
const val HOME = -1          // token still in its home box
val DICE_VALUES = listOf(1, 2, 3, 4, 8)
val NAMES = listOf("Yellow", "Blue", "Green", "Red")          // turn order: right, top, left, bottom (anti-clockwise)

/** Cells of the square loop from (lo,lo) to (hi,hi), anti-clockwise, starting at its top-right corner. */
private fun squareLoop(lo: Int, hi: Int): List<Pair<Int, Int>> =
    (hi downTo lo).map { it to lo } + (lo + 1..hi).map { lo to it } +
        (lo + 1..hi).map { it to hi } + (hi - 1 downTo lo + 1).map { hi to it }

/** Everything that depends on the board size: the outer ring, the inner loops, the path length and the safe cells. */
class BoardSpec(val n: Int) {
    val mid = n / 2                                   // centre row/column index
    /** Outer ring, anti-clockwise; index 0 = Yellow's home box (right-middle). */
    val ring: List<Pair<Int, Int>> =
        (mid downTo 0).map { (n - 1) to it } + (n - 2 downTo 0).map { it to 0 } +
            (1 until n).map { 0 to it } + (1 until n).map { it to (n - 1) } + (n - 2 downTo mid + 1).map { (n - 1) to it }
    val track = ring.size                             // outer ring cells
    val start = IntArray(4) { it * track / 4 }        // outer-ring index of each colour's home box
    /** Yellow's inner path: every inner loop in turn (outside in), each starting at its top-right corner. */
    val inner: List<Pair<Int, Int>> = buildList {
        var k = 1
        while (n - 2 * k >= 3) { addAll(squareLoop(k, n - 1 - k)); k++ }
    }
    /** Last outer cell on the path: the cell right next to the corner of the first inner loop (E2 on 5x5, G2 on 7x7). */
    val outerEnd = track + mid - 1
    /** Centre cell: the only place that needs an exact roll. */
    val final = outerEnd + inner.size + 1
    /** First position of the innermost loop (the 8 cells around the centre). A token that overshoots the centre circles it. */
    val loopStart = final - 8
    val safe: Set<Pair<Int, Int>> = start.map { ring[it] }.toSet()   // the four home boxes

    fun globalIndex(player: Int, rel: Int) = (start[player] + rel) % track
}

val SPEC5 = BoardSpec(5)
val SPEC7 = BoardSpec(7)
fun specOf(size: Int) = if (size == 7) SPEC7 else SPEC5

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
    val held: Int = 0,                              // captures already made in the move waiting for [choice]
    val size: Int = 5,                              // board is size x size (5 or 7)
    val captureFirst: Boolean = false,              // option: a player must capture a token before entering the inner path
    val hasCaptured: List<Boolean> = List(4) { false },  // per colour: has captured at least one opponent token
    val returning: List<Boolean> = List(4) { false }     // per colour: stuck at the entry cell without a capture, tokens going back home
) {
    val spec: BoardSpec get() = specOf(size)
    /** Whose tokens move now: normally the current player; a finished companion rolls for their partner. */
    val actor: Int get() = if (teams && current in ranking) (current + 2) % 4 else current
}

/** Single mode: 2 players = Red & Blue, 3 = Red, Yellow & Blue, 4 = all. Companion mode is always 4 players. */
fun newGame(count: Int, teams: Boolean, size: Int = 5, captureFirst: Boolean = false): GameState {
    val pl = if (teams) listOf(0, 1, 2, 3) else when (count) { 2 -> listOf(1, 3); 3 -> listOf(0, 1, 3); else -> listOf(0, 1, 2, 3) }
    return GameState(players = pl, teams = teams, size = size, captureFirst = captureFirst)
}

/** True while [p] may not enter the inner path yet (option "capture a token first"). */
fun innerLocked(s: GameState, p: Int) = s.captureFirst && !s.hasCaptured[p]

/** Companions: Yellow(0)+Green(2) and Blue(1)+Red(3). */
fun teamOf(p: Int) = p % 2

// ---------- Rules ----------
fun legalMoves(pos: List<Int>, dice: Int, sp: BoardSpec, locked: Boolean = false): List<Move> {
    val moves = mutableListOf<Move>()
    // only a 1 brings a token out - whichever home token the player taps is the one that moves
    if (dice == 1) pos.forEachIndexed { i, p -> if (p == HOME) moves += Move(i, 1) }
    pos.forEachIndexed { i, p ->
        // Tokens move freely; the only stop is before the centre (exact roll to land on C3).
        // locked: a token may travel the outer track up to its entry cell (E2 / G2) but cannot step into the inner path
        val limit = if (locked) sp.outerEnd else sp.final
        if (p != HOME && p < sp.final) {
            if (p + dice <= limit) moves += Move(i, p + dice)
            // overshooting the centre: only a player's very last token keeps circling the innermost loop until an exact roll lands on the centre
            else if (!locked && p >= sp.loopStart && pos.count { it == sp.final } == pos.size - 1) moves += Move(i, sp.loopStart + (p - sp.loopStart + dice - 8))
        }
    }
    return moves
}

/** Board cell (col,row) of a token position on the outer ring or inner ring, null for home/centre. */
fun cellOf(p: Int, pos: Int, sp: BoardSpec): Pair<Int, Int>? = when {
    pos in 1..sp.outerEnd -> sp.ring[sp.globalIndex(p, pos)]
    pos in sp.outerEnd + 1 until sp.final -> rotCell(sp.inner[pos - sp.outerEnd - 1], p, sp.n)
    else -> null
}

fun rotCell(c: Pair<Int, Int>, turns: Int, n: Int): Pair<Int, Int> {
    var x = c.first; var y = c.second
    repeat(turns) { val nx = y; val ny = n - 1 - x; x = nx; y = ny }
    return x to y
}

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
        val sp = s.spec
        val pos = s.positions.map { it.toMutableList() }
        pos[p][m.token] = m.to

        // Capture rules (outer or inner cells; home boxes and the centre are safe):
        //  - a lone token is captured,
        //  - two tokens of the same player (or the same team in companion mode) in a cell are safe,
        //  - three or more: only one is captured (the mover picks which when two colours share the cell).
        var captured = 0
        var choice: List<Pair<Int, Int>> = emptyList()
        val cell = cellOf(p, m.to, sp)
        if (cell != null && cell !in sp.safe) {
            val groups = LinkedHashMap<Int, MutableList<Pair<Int, Int>>>()
            for (q in 0..3) if (q != p && !(s.teams && teamOf(q) == teamOf(p))) for (i in 0..3) {
                val qp = pos[q][i]
                if (qp != HOME && cellOf(q, qp, sp) == cell) groups.getOrPut(if (s.teams) teamOf(q) else q) { mutableListOf() }.add(q to i)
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
        if (pos[p].all { it == s.spec.final } && p !in ranking) ranking = ranking + p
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
        val unlocked = innerLocked(s, p) && captured > 0
        val hc = if (captured > 0) s.hasCaptured.mapIndexed { q, b -> b || q == p } else s.hasCaptured
        val ns = s.copy(positions = newPos, pending = pending, ranking = ranking, dice = null, legal = emptyList(), hasCaptured = hc)
        val note = if (captured > 0) "Captured! Bonus 4 earned. " + (if (unlocked) "Inner path unlocked. " else "") else ""
        if (p in ranking) return pass(ns).let { it.copy(message = note + it.message) }
        val o = options(ns)
        return if (o != null) ns.copy(dice = o.first, legal = o.second, message = "$note${NAMES[p]}: tap a token to move ${o.first}")
        else finish(ns.copy(pending = emptyList())).let { it.copy(message = note + it.message) }
    }

    /** First stored value (oldest first) that has a legal move. */
    private fun options(s: GameState): Pair<Int, List<Move>>? {
        for (v in s.pending.distinct()) {
            val m = legalMoves(s.positions[s.actor], v, s.spec, innerLocked(s, s.actor))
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
        val sp = s.spec
        var pos = s.positions
        var ret = s.returning
        var n = s.current
        var notes = ""
        for (guard in 0 until 40) {
            n = nextPlayer(s, n)
            val who = n
            var i = if (s.teams && n in s.ranking) pos[n].indexOf(sp.final) else -1
            var capturelessReturn = false
            // "Capture token first": a player whose four tokens all got stuck at the entry cell without a capture loses
            // one token back to home every turn (turn skipped) until all four are home, then starts over.
            if (i < 0 && innerLocked(s, n) && n !in s.ranking && (ret[n] || pos[n].all { it == sp.outerEnd })) {
                i = pos[n].indexOf(sp.outerEnd)
                if (i < 0) ret = ret.mapIndexed { q, b -> if (q == who) false else b }
                else capturelessReturn = true
            }
            if (i < 0) break
            pos = pos.mapIndexed { q, l -> if (q == who) l.toMutableList().also { it[i] = HOME } else l }
            if (capturelessReturn) {
                val left = pos[n].any { it == sp.outerEnd }
                ret = ret.mapIndexed { q, b -> if (q == who) left else b }
                notes += "${NAMES[n]} captured nothing - a token goes back home. "
            } else notes += "${NAMES[n]}'s token comes back home. "
        }
        val helping = s.teams && n in s.ranking
        val turn = if (helping) "${NAMES[n]} rolls for ${NAMES[(n + 2) % 4]} - roll the dice" else "${NAMES[n]}'s turn - roll the dice"
        return s.copy(
            positions = pos, returning = ret, current = n, canRoll = true, dice = null, legal = emptyList(), pending = emptyList(),
            extra = 0, lastRoll = null, choice = emptyList(), held = 0, message = notes + turn
        )
    }
}

// ---------- Token selection helpers ----------
/** Token ids the current player may tap right now. */
fun movableTokens(s: GameState): Set<Int> = if (s.dice == null) emptySet() else s.legal.map { it.token }.toSet()

/** The legal move triggered by tapping token [id] (a home token leaves home itself). */
fun moveFor(s: GameState, id: Int): Move? = s.legal.firstOrNull { it.token == id }

// ---------- Board geometry (n x n grid, cell units) ----------
// Yellow home = right-middle, Blue = top-middle, Green = left-middle, Red = bottom-middle.

/** Rotate a point 90 degrees anti-clockwise on screen (Yellow -> Blue -> Green -> Red) around the board centre. */
fun rot(o: Offset, turns: Int, n: Int): Offset {
    var x = o.x; var y = o.y
    repeat(turns) { val nx = y; val ny = n.toFloat() - x; x = nx; y = ny }
    return Offset(x, y)
}

/** [height] is the drawn height of the token in cell units (width = height * 32 / 36). */
data class TokenDraw(val player: Int, val id: Int, val center: Offset, val height: Float, val lift: Float = 0f, val golden: Boolean = false)

/** Where finished tokens rest: inside the player's triangle of the centre cell. */
fun finishSpot(sp: BoardSpec, p: Int, offsetY: Float = 0f) = rot(Offset(sp.mid + .8f, sp.mid + .5f + offsetY), p, sp.n)

/**
 * Lays tokens out so they never spill into neighbouring cells:
 *  - tokens waiting at home keep a fixed 2x2 slot (by id) inside their home box;
 *  - several tokens sharing any other cell are arranged in a neat grid and shrunk to fit;
 *  - finished tokens sit in their colour's triangle in the centre.
 */
fun layoutTokens(s: GameState): List<TokenDraw> {
    val sp = s.spec
    val out = mutableListOf<TokenDraw>()
    val byCell = LinkedHashMap<Pair<Int, Int>, MutableList<Pair<Int, Int>>>()   // cell -> (player, id)
    for (p in s.players) {
        val finished = (0..3).filter { s.positions[p][it] == sp.final }
        finished.forEachIndexed { k, id ->
            out += TokenDraw(p, id, finishSpot(sp, p, (k - (finished.size - 1) / 2f) * .12f), 0.26f)
        }
        for (id in 0..3) {
            val pos = s.positions[p][id]
            if (pos == sp.final) continue
            val cell = if (pos == HOME) sp.ring[sp.start[p]] else (cellOf(p, pos, sp) ?: continue)
            byCell.getOrPut(cell) { mutableListOf() }.add(p to id)
        }
    }
    for ((cell, items) in byCell) {
        val cx = cell.first + .5f
        val cy = cell.second + .5f
        val owner = sp.start.indexOfFirst { sp.ring[it] == cell }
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
    return out.map { it.copy(golden = readyToGoInside(s.positions[it.player][it.id], sp)) }
}

/** True once a token has finished its outer lap (back at its own home box or beyond) and is heading inside. */
fun readyToGoInside(pos: Int, sp: BoardSpec) = pos >= sp.track && pos < sp.final

// ---------- Step-by-step move animation ----------
/** A token hopping from [from] to [to]; [progress] runs 0..hops (one unit per cell). */
data class MoveAnim(val player: Int, val token: Int, val from: Int, val to: Int, val progress: Float = 0f)

/** Positions a token visits for a move, start included: usually from..to, but a move that wrapped round the innermost loop goes on past its end. */
fun movePath(sp: BoardSpec, from: Int, to: Int): List<Int> = when {
    from == HOME -> listOf(HOME, 1)
    to > from -> (from..to).toList()
    else -> (from until sp.final).toList() + (sp.loopStart..to).toList()
}

fun animHops(sp: BoardSpec, from: Int, to: Int) = movePath(sp, from, to).size - 1

private fun stepCenter(sp: BoardSpec, p: Int, q: Int, homeSlot: Offset): Offset = when {
    q == HOME -> homeSlot
    q == sp.final -> finishSpot(sp, p)
    else -> cellOf(p, q, sp)!!.let { Offset(it.first + .5f, it.second + .5f) }
}

/** Where the hopping token is drawn right now: cell by cell, with a small jump between cells. */
fun animatedDraw(sp: BoardSpec, a: MoveAnim, base: TokenDraw): TokenDraw {
    val seq = movePath(sp, a.from, a.to)
    val i = a.progress.toInt().coerceIn(0, seq.size - 2)
    val f = (a.progress - i).coerceIn(0f, 1f)
    val c0 = stepCenter(sp, a.player, seq[i], base.center)
    val c1 = stepCenter(sp, a.player, seq[i + 1], base.center)
    val center = Offset(c0.x + (c1.x - c0.x) * f, c0.y + (c1.y - c0.y) * f)
    val full = 0.7f
    val h = when {
        seq[i] == HOME -> base.height + (full - base.height) * f
        seq[i + 1] == sp.final -> full + (0.26f - full) * f
        else -> full
    }
    return base.copy(golden = readyToGoInside(seq[i], sp) || (f >= .5f && readyToGoInside(seq[i + 1], sp)), center = center, height = h, lift = sin(PI * f).toFloat() * .16f)
}
