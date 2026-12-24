package com.loomy.yiqu.game.othello

import kotlin.random.Random

/** 黑白棋（奥赛罗）：8×8 棋盘，1 = 玩家（黑，先行），2 = 电脑（白）。 */
object Othello {
    const val N = 8
    const val N2 = 64

    fun initial(): IntArray {
        val b = IntArray(N2)
        b[27] = 2; b[28] = 1
        b[35] = 1; b[36] = 2
        return b
    }

    /** 把 pos 落在 side 一方后，所有被夹住的对方棋子位置（int 列表）。 */
    fun flips(b: IntArray, pos: Int, side: Int, out: IntArray? = null): Int {
        if (b[pos] != 0) return 0
        val r0 = pos / N
        val c0 = pos % N
        val opp = 3 - side
        var n = 0
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            var r = r0 + dr
            var c = c0 + dc
            var cnt = 0
            while (r in 0 until N && c in 0 until N && b[r * N + c] == opp) {
                r += dr; c += dc; cnt++
            }
            if (cnt > 0 && r in 0 until N && c in 0 until N && b[r * N + c] == side) {
                var rr = r0 + dr
                var cc = c0 + dc
                repeat(cnt) {
                    if (out != null && n < out.size) out[n] = rr * N + cc
                    n++
                    rr += dr; cc += dc
                }
            }
        }
        return n
    }

    fun moves(b: IntArray, side: Int): IntArray {
        val out = IntArray(32)
        var n = 0
        val tmp = IntArray(16)
        for (p in 0 until N2) {
            if (b[p] != 0) continue
            if (flips(b, p, side, tmp) > 0) out[n++] = p
        }
        return out.copyOf(n)
    }

    fun apply(b: IntArray, side: Int, pos: Int): IntArray {
        val nb = b.copyOf()
        val tmp = IntArray(16)
        val k = flips(b, pos, side, tmp)
        nb[pos] = side
        for (i in 0 until k) nb[tmp[i]] = side
        return nb
    }

    fun count(b: IntArray, side: Int): Int = b.count { it == side }
}

/**
 * 黑白棋电脑棋手：位置权重表 + 行动力 + 稳定子粗估，Alpha-Beta 搜索。
 * 等级 1..5：入门 / 初级 / 中级 / 高级 / 大师。
 */
class OthelloAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private var deadline = 0L
    private var aborted = false

    companion object {
        const val INF = 1_000_000
        val WEIGHT = intArrayOf(
            120, -24, 20, 5, 5, 20, -24, 120,
            -24, -46, -6, -3, -3, -6, -46, -24,
            20, -6, 14, 2, 2, 14, -6, 20,
            5, -3, 2, 0, 0, 2, -3, 5,
            5, -3, 2, 0, 0, 2, -3, 5,
            20, -6, 14, 2, 2, 14, -6, 20,
            -24, -46, -6, -3, -3, -6, -46, -24,
            120, -24, 20, 5, 5, 20, -24, 120,
        )
    }

    private fun evalFor(b: IntArray, side: Int): Int {
        // 从 side 视角：位置权重差 + 行动力差 + 终局子数差
        var s = 0
        var my = 0
        var op = 0
        for (i in 0 until 64) {
            if (b[i] == side) { s += WEIGHT[i]; my++ } else if (b[i] != 0) { s -= WEIGHT[i]; op++ }
        }
        val myMoves = Othello.moves(b, side).size
        val opMoves = Othello.moves(b, 3 - side).size
        s += (myMoves - opMoves) * 8
        val empties = 64 - my - op
        if (empties <= 12) s += (my - op) * 6
        return s
    }

    fun chooseMove(board: IntArray, side: Int): Int {
        val mm = Othello.moves(board, side)
        if (mm.isEmpty()) return -1
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        val depth = when (level) { 2 -> 1; 3 -> 2; 4 -> 4; else -> 6 }
        val budget = when (level) { 2 -> 50; 3 -> 200; 4 -> 600; else -> 1000 }
        deadline = System.nanoTime() + budget * 1_000_000L
        aborted = false
        var best = mm[0]
        var bestScore = -INF
        for (d in 1..depth) {
            var alpha = -INF
            var iterBest = -1
            var iterScore = -INF
            for (p in mm) {
                val nb = Othello.apply(board, side, p)
                val sc = -search(nb, 3 - side, d - 1, -INF, -alpha)
                if (sc > iterScore) { iterScore = sc; iterBest = p }
                if (sc > alpha) alpha = sc
                if (aborted) break
            }
            if (iterBest >= 0 && (d == 1 || !aborted)) { best = iterBest; bestScore = iterScore }
            if (aborted || bestScore >= INF - 10) break
        }
        // 低级难度偶尔走次优
        if (level == 2 && rng.nextDouble() < 0.25) return mm[rng.nextInt(mm.size)]
        return best
    }

    private fun search(b: IntArray, side: Int, depth: Int, alpha0: Int, beta0: Int): Int {
        if ((System.nanoTime() and 255L) == 0L && System.nanoTime() > deadline) aborted = true
        if (aborted) return 0
        val myMoves = Othello.moves(b, side)
        val oppMoves = Othello.moves(b, 3 - side)
        if (myMoves.isEmpty() && oppMoves.isEmpty()) {
            val diff = Othello.count(b, side) - Othello.count(b, 3 - side)
            return diff * 1000 + (if (diff > 0) 1 else if (diff < 0) -1 else 0)
        }
        if (depth <= 0) return evalFor(b, side)
        if (myMoves.isEmpty()) {
            // 必须让手
            return -search(b, 3 - side, depth - 1, -beta0, -alpha0)
        }
        var best = -INF
        var alpha = alpha0
        for (p in myMoves) {
            val nb = Othello.apply(b, side, p)
            val sc = -search(nb, 3 - side, depth - 1, -beta0, -alpha)
            if (sc > best) best = sc
            if (best > alpha) alpha = best
            if (alpha >= beta0 || aborted) break
        }
        return best
    }
}