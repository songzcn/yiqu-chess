package com.loomy.yiqu.game.witstorm

import kotlin.random.Random

/**
 * 风暴棋（机智风暴 / Wit Storm）：3×3 棋盘，双方各 12 枚棋子。
 * 轮流把一枚棋子落进任意格（可叠在棋子上）；某格叠到 4 枚时引发「风暴」：
 * 由上至下取出 4 枚，依次派放到该格的上、右、下、左四格；出界则回到棋主手中。
 * 若风暴后又叠满 4 枚，继续连锁。先把手中 12 枚全部放上棋盘者胜。
 */
class WitState(val cells: LongArray, val hand0: Int, val hand1: Int, val turn: Int)

object WitStorm {
    const val N = 9
    val DR = intArrayOf(-1, 0, 1, 0)
    val DC = intArrayOf(0, 1, 0, -1)

    fun initial(): WitState = WitState(LongArray(N), 12, 12, 0)

    fun size(code: Long): Int {
        var s = 0
        while (s < 24 && ((code ushr (2 * s)) and 3L) != 0L) s++
        return s
    }

    private fun push(code: Long, piece: Int): Long = code or (piece.toLong() shl (2 * size(code)))

    private fun popTop(code: Long): Pair<Long, Int> {
        val s = size(code)
        val piece = ((code ushr (2 * (s - 1))) and 3L).toInt()
        val rest = if (s == 1) 0L else code and ((1L shl (2 * (s - 1))) - 1L)
        return rest to piece
    }

    fun moves(s: WitState): IntArray {
        if (s.turn == 0 && s.hand0 <= 0) return IntArray(0)
        if (s.turn == 1 && s.hand1 <= 0) return IntArray(0)
        return intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8)
    }

    fun apply(s: WitState, cell: Int, deadlock: BooleanArray? = null): WitState {
        val cells = s.cells.copyOf()
        var h0 = s.hand0
        var h1 = s.hand1
        val piece = s.turn + 1
        if (s.turn == 0) h0-- else h1--
        cells[cell] = push(cells[cell], piece)
        var guard = 0
        while (guard++ < 600) {
            var found = -1
            for (i in 0 until N) if (size(cells[i]) >= 4) { found = i; break }
            if (found < 0) break
            val r = found / 3
            val c = found % 3
            var code = cells[found]
            for (d in 0..3) {
                val p: Int
                val pair = popTop(code)
                code = pair.first
                p = pair.second
                val nr = r + DR[d]
                val nc = c + DC[d]
                if (nr !in 0..2 || nc !in 0..2) {
                    // 出界 → 还给棋主
                    if (p == 1) h0++ else h1++
                } else {
                    val t = nr * 3 + nc
                    cells[t] = push(cells[t], p)
                }
            }
            cells[found] = code
        }
        if (guard >= 600 && deadlock != null) deadlock[0] = true
        return WitState(cells, h0, h1, 1 - s.turn)
    }

    /** -1 进行中；0 玩家胜；1 电脑胜；2 和（风暴死循环）。 */
    fun result(s: WitState, movedBy: Int, deadlock: Boolean): Int {
        if (deadlock) return 2
        if (movedBy == 0 && s.hand0 == 0) return 0
        if (movedBy == 1 && s.hand1 == 0) return 1
        if (s.turn == 0 && s.hand0 == 0) return 0
        if (s.turn == 1 && s.hand1 == 0) return 1
        return -1
    }
}

class WitAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private var deadline = 0L
    private var aborted = false

    fun chooseMove(s: WitState): Int {
        val mm = WitStorm.moves(s)
        if (mm.isEmpty()) return -1
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        val depth = when (level) { 2 -> 1; 3 -> 2; 4 -> 3; else -> 4 }
        deadline = System.nanoTime() + (when (level) { 2 -> 60; 3 -> 200; 4 -> 450; else -> 800 }) * 1_000_000L
        aborted = false
        var best = mm[0]
        var bestScore = -INF
        for (d in 1..depth) {
            var alpha = -INF
            var iterBest = -1
            var iterScore = -INF
            for (m in mm) {
                val sc = -negamax(WitStorm.apply(s, m), 1 - s.turn, d - 1, -INF, -alpha)
                if (sc > iterScore) { iterScore = sc; iterBest = m }
                if (sc > alpha) alpha = sc
                if (aborted) break
            }
            if (iterBest >= 0 && (d == 1 || !aborted)) { best = iterBest; bestScore = iterScore }
            if (aborted || bestScore >= INF - 10) break
        }
        return best
    }

    private fun negamax(s: WitState, movedBy: Int, depth: Int, alpha0: Int, beta0: Int): Int {
        if ((System.nanoTime() and 255L) == 0L && System.nanoTime() > deadline) aborted = true
        if (aborted) return 0
        val r = WitStorm.result(s, movedBy, false)
        if (r != -1) return if (r == movedBy) 10000 + depth else -(10000 + depth)
        if (depth <= 0) return evalFor(s, s.turn)
        val mm = WitStorm.moves(s)
        if (mm.isEmpty()) return 0
        var best = -INF
        var alpha = alpha0
        for (m in mm) {
            val sc = -negamax(WitStorm.apply(s, m), s.turn, depth - 1, -beta0, -alpha)
            if (sc > best) best = sc
            if (best > alpha) alpha = best
            if (alpha >= beta0 || aborted) break
        }
        return best
    }

    private fun evalFor(s: WitState, side: Int): Int {
        // 手中棋子越少越好（越快放完获胜）；棋盘上自己的棋子越多越好
        var onBoard0 = 0
        var onBoard1 = 0
        val stacks = IntArray(9)
        for (i in 0 until 9) {
            val code = s.cells[i]
            val sz = WitStorm.size(code)
            stacks[i] = sz
            for (k in 0 until sz) {
                val p = ((code ushr (2 * k)) and 3L).toInt()
                if (p == 1) onBoard0++ else if (p == 2) onBoard1++
            }
        }
        var v = (onBoard0 - onBoard1) * 12 + (s.hand1 - s.hand0) * 3
        // 三连叠逼近风暴的格子：自己回合能落进去的更有价值
        for (i in 0 until 9) if (stacks[i] >= 3) v += if (s.turn == 0) 4 else -4
        return if (side == 0) v else -v
    }

    companion object { const val INF = 1_000_000 }
}