package com.chokana.game

import android.app.Activity
import android.os.Bundle
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Color
import kotlin.random.Random

private val INK = Color.rgb(24, 35, 51)
private val MUTED = Color.rgb(112, 125, 142)
private val PAPER = Color.rgb(247, 249, 252)
private val COLORS = intArrayOf(Color.rgb(250, 190, 45), Color.rgb(47, 105, 237), Color.rgb(34, 177, 103), Color.rgb(239, 65, 69))
private val NAMES = arrayOf("Yellow", "Blue", "Green", "Red")

class MainActivity : Activity() {
    private data class Token(var progress: Int = -1)
    private val tokens = Array(4) { Array(4) { Token() } }
    private var turn = 0
    private var die = 0
    private var selected = -1
    private val rankings = mutableListOf<Int>()
    private var finished = false
    private lateinit var root: LinearLayout
    private lateinit var board: BoardView
    private lateinit var status: TextView
    private lateinit var diceButton: Button
    private lateinit var tokenRow: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showHome() }
    private fun base(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(16)); setBackgroundColor(PAPER) }
    private fun text(value: String, size: Float, color: Int = INK, bold: Boolean = false) = TextView(this).apply { text = value; textSize = size; setTextColor(color); if (bold) setTypeface(null, 1) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun button(label: String, color: Int = INK): Button = Button(this).apply { text = label; setTextColor(Color.WHITE); setBackgroundColor(color); isAllCaps = false; textSize = 15f }

    private fun showHome() {
        root = base(); root.gravity = Gravity.CENTER_VERTICAL
        root.addView(text("CHOKANA", 15f, MUTED, true))
        root.addView(text("A game of\nfortune & strategy", 34f, INK, true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        root.addView(text("Four colors. One shared track. Bring all four tokens home to claim your place.", 16f, MUTED), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        root.addView(button("Start game", Color.rgb(41, 99, 235)).apply { setOnClickListener { resetGame(); showGame() } }, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(30) })
        root.addView(text("YELLOW   •   BLUE   •   GREEN   •   RED", 12f, MUTED, true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22) })
        setContentView(root)
    }

    private fun showGame() {
        root = base()
        root.addView(text("CHOKANA     ·     CLASSIC", 12f, MUTED, true))
        root.addView(text("Your turn", 26f, INK, true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        status = text("Yellow begins. Roll a 1 to bring a token onto the track.", 14f, MUTED)
        root.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        board = BoardView(this); root.addView(board, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14); bottomMargin = dp(12) })
        root.addView(text("CHOOSE A TOKEN", 11f, MUTED, true))
        tokenRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(8)) }
        root.addView(tokenRow)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        diceButton = button("Roll dice", Color.rgb(41, 99, 235)); actions.addView(diceButton, LinearLayout.LayoutParams(0, dp(54), 1f))
        diceButton.setOnClickListener { roll() }
        root.addView(actions)
        root.addView(text("Roll 4 or 8 for an extra turn  ·  Exact finish required", 11f, MUTED), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        refresh(); setContentView(root)
    }

    private fun refresh() {
        if (!::status.isInitialized || !::board.isInitialized) return
        if (finished) { showResults(); return }
        status.text = if (die == 0) "${NAMES[turn]}'s turn  ·  Roll to play" else "${NAMES[turn]} rolled $die  ·  ${if (selected < 0) "Choose a highlighted token" else "Tap Move to play"}"
        status.setTextColor(COLORS[turn]); board.invalidate()
        tokenRow.removeAllViews()
        for (i in 0..3) {
            val t = button("${i+1}${if (selected == i) " ✓" else ""}", if (selected == i) COLORS[turn] else Color.WHITE)
            t.setTextColor(if (selected == i) Color.WHITE else COLORS[turn]); t.setOnClickListener { if (die != 0) { selected = i; refresh() } }
            tokenRow.addView(t, LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        diceButton.text = if (die == 0) "Roll dice" else if (selected >= 0) "Move token  →" else "Select a token"
        diceButton.isEnabled = die == 0 || selected >= 0
        diceButton.setOnClickListener { if (die == 0) roll() else if (selected >= 0) moveSelected() }
    }

    private fun roll() {
        if (finished || die != 0) return
        die = intArrayOf(1, 2, 3, 4, 8).random(); selected = -1
        val eligible = (0..3).filter { canMove(it, die) }
        if (eligible.isEmpty()) { val extra = die == 4 || die == 8; die = 0; if (!extra) nextTurn(); refresh(); return }
        refresh()
    }
    private fun canMove(index: Int, roll: Int): Boolean {
        val p = tokens[turn][index].progress
        if (p == -1) return roll == 1
        return p < 56 && p + roll <= 56
    }
    private fun moveSelected() {
        val token = tokens[turn][selected]
        if (!canMove(selected, die)) { status.text = "That token cannot move with this roll."; return }
        if (token.progress == -1) token.progress = 0 else token.progress += die
        var captured = false
        if (token.progress in 0..51) {
            val cell = (start(turn) + token.progress) % 52
            if (cell !in safeCells()) for (p in 0..3) if (p != turn) for (enemy in tokens[p]) {
                if (enemy.progress in 0..51 && (start(p) + enemy.progress) % 52 == cell) { enemy.progress = -1; captured = true }
            }
        }
        if (tokens[turn].all { it.progress >= 56 } && turn !in rankings) { rankings.add(turn); if (rankings.size == 3) { rankings.add((0..3).first { it !in rankings }); finished = true } }
        val extra = die == 4 || die == 8
        die = 0; selected = -1
        if (!extra && !finished) nextTurn()
        status.text = if (captured) "Captured! The opponent's token returns home." else "Move complete."
        refresh()
    }
    private fun nextTurn() { var n = turn; do { n = (n + 1) % 4 } while (n in rankings); turn = n }
    private fun start(player: Int) = intArrayOf(0, 13, 26, 39)[player]
    private fun safeCells() = setOf(0, 13, 26, 39)
    private fun resetGame() { for (p in 0..3) for (t in 0..3) tokens[p][t].progress = -1; turn = 0; die = 0; selected = -1; rankings.clear(); finished = false }

    private fun showResults() {
        root.removeAllViews(); root.gravity = Gravity.CENTER_VERTICAL
        root.addView(text("GAME COMPLETE", 12f, MUTED, true))
        root.addView(text("Well played.", 32f, INK, true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        for ((rank, player) in rankings.withIndex()) root.addView(text("${rank + 1}${when(rank){0->"st";1->"nd";2->"rd";else->"th"}}     ${NAMES[player]}${if(rank==0) "   ·   Winner" else ""}", 18f, COLORS[player], true), LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        root.addView(button("Start new game", Color.rgb(41, 99, 235)).apply { setOnClickListener { resetGame(); showGame() } }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(24) })
        root.addView(button("Back to home").apply { setOnClickListener { showHome() } }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) })
        setContentView(root)
    }

    inner class BoardView(context: android.content.Context) : View(context) {
        private val paint = Paint(3)
        private val route = listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0, 4 to 1, 4 to 2, 4 to 3, 4 to 4, 3 to 4, 2 to 4, 1 to 4, 0 to 4, 0 to 3, 0 to 2, 0 to 1)
        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val side = minOf(width.toFloat(), height.toFloat())
            val left = (width - side) / 2
            val top = (height - side) / 2
            val cell = side / 5f
            paint.color = Color.WHITE
            c.drawRoundRect(left, top, left + side, top + side, dp(12).toFloat(), dp(12).toFloat(), paint)
            for (row in 0..4) for (col in 0..4) {
                paint.color = if (row == 2 && col == 2) Color.rgb(243, 246, 250) else Color.WHITE
                c.drawRect(left + col * cell, top + row * cell, left + (col + 1) * cell, top + (row + 1) * cell, paint)
                paint.color = Color.rgb(220, 226, 235)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(1).toFloat()
                c.drawRect(left + col * cell, top + row * cell, left + (col + 1) * cell, top + (row + 1) * cell, paint)
                paint.style = Paint.Style.FILL
            }
            val homes = arrayOf(4 to 2, 2 to 0, 0 to 2, 2 to 4)
            for (p in 0..3) {
                val (col, row) = homes[p]
                paint.color = COLORS[p]
                c.drawRect(left + col * cell + 2, top + row * cell + 2, left + (col + 1) * cell - 2, top + (row + 1) * cell - 2, paint)
                for (t in 0..3) if (tokens[p][t].progress < 0) {
                    drawToken(c, left + (col + .5f + if (t % 2 == 0) -0.23f else 0.23f) * cell, top + (row + .5f + if (t < 2) -0.23f else 0.23f) * cell, cell * .12f, Color.WHITE)
                }
            }
            val arrows = listOf(
                Triple(0 to 0, "↓", COLORS[0]), Triple(1 to 0, "←", COLORS[1]), Triple(4 to 0, "←", COLORS[0]),
                Triple(1 to 1, "↓", COLORS[0]), Triple(2 to 1, "↓", COLORS[1]), Triple(3 to 1, "←", COLORS[2]), Triple(4 to 1, "↑", COLORS[0]),
                Triple(1 to 2, "→", COLORS[2]), Triple(3 to 2, "←", COLORS[0]),
                Triple(0 to 3, "↓", COLORS[2]), Triple(1 to 3, "→", COLORS[1]), Triple(2 to 3, "↑", COLORS[3]), Triple(3 to 3, "↑", COLORS[2]),
                Triple(0 to 4, "→", COLORS[2]), Triple(3 to 4, "→", COLORS[3]), Triple(4 to 4, "↑", COLORS[3])
            )
            for ((coordinate, arrow, color) in arrows) {
                val (col, row) = coordinate
                paint.color = color
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = cell * .48f
                paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
                c.drawText(arrow, left + (col + .5f) * cell, top + (row + .66f) * cell, paint)
            }
            // Four-color finish hub, echoing the supplied board's center.
            val cx = left + 2.5f * cell; val cy = top + 2.5f * cell
            val hub = arrayOf(COLORS[1], COLORS[3], COLORS[0], COLORS[2])
            for (i in 0..3) {
                paint.color = hub[i]
                val path = android.graphics.Path().apply {
                    when (i) {
                        0 -> { moveTo(cx, cy); lineTo(cx-cell*.48f, cy-cell*.48f); lineTo(cx+cell*.48f, cy-cell*.48f) }
                        1 -> { moveTo(cx, cy); lineTo(cx+cell*.48f, cy-cell*.48f); lineTo(cx+cell*.48f, cy+cell*.48f) }
                        2 -> { moveTo(cx, cy); lineTo(cx+cell*.48f, cy+cell*.48f); lineTo(cx-cell*.48f, cy+cell*.48f) }
                        else -> { moveTo(cx, cy); lineTo(cx-cell*.48f, cy+cell*.48f); lineTo(cx-cell*.48f, cy-cell*.48f) }
                    }
                    close()
                }
                c.drawPath(path, paint)
            }
            for (p in 0..3) for (t in 0..3) {
                val progress = tokens[p][t].progress
                if (progress >= 0) {
                    val xy = if (progress < 52) route[(start(p) + progress) % route.size] else when (p) {
                        0 -> if (progress == 56) 2 to 2 else 3 to 2
                        1 -> if (progress == 56) 2 to 2 else 2 to 1
                        2 -> if (progress == 56) 2 to 2 else 1 to 2
                        else -> if (progress == 56) 2 to 2 else 2 to 3
                    }
                    drawToken(c, left + (xy.first + .5f) * cell, top + (xy.second + .5f) * cell, cell * .13f, COLORS[p])
                }
            }
        }
        private fun drawToken(c:Canvas,x:Float,y:Float,r:Float,color:Int) { paint.color=Color.WHITE; c.drawCircle(x,y,r+dp(2),paint); paint.color=color; c.drawCircle(x,y,r,paint); paint.color=Color.WHITE; paint.textSize=r; paint.textAlign=Paint.Align.CENTER; c.drawText("•",x,y+r*.35f,paint) }
        override fun onTouchEvent(event: android.view.MotionEvent): Boolean { if(event.action==android.view.MotionEvent.ACTION_UP && die!=0) { val eligible=(0..3).filter{canMove(it,die)}; if(eligible.size==1){selected=eligible.first();refresh()} else { val index=eligible.firstOrNull(); if(index!=null){selected=index;refresh()} }; return true }; return true }
    }
}
