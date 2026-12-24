package com.loomy.yiqu.game.kalah

import kotlin.random.Random

/**
 * 播棋（Kalah / 非洲播棋）：双方各 6 个坑 + 1 个「仓」，开局每坑 4 颗石子。
 * 棋盘数组 14 格：0..5 = 玩家坑（左→右），6 = 玩家仓，7..12 = 电脑坑（播种顺序方向），13 = 电脑仓。
 * 播种顺序：0→1→…→5→6(自家仓)→7→…→12→(跳过对方仓 13)→0…
 */
class KalahGame(val pits: Int = 6, val stones: Int = 4) {
    val playerStore = pits
    val aiStore = 2 * pits + 1
    val n = 2 * pits + 2

    fun initial(): IntArray {
        val b = IntArray(n) { stones }
        b[playerStore] = 0
        b[aiStore] = 0
        return b
    }

    private fun next(i: Int, side: Int): Int {
        var j = (i + 1) % n
        if (side == 0 && j == aiStore) j = (j + 1) % n
        if (side == 1 && j == playerStore) j = (j + 1) % n
        return j
    }

    /** 该方可以选择的坑位。 */
    fun pitsOf(side: Int): IntRange = if (side == 0) 0 until pits else (pits + 1) until (2 * pits + 1)

    fun moves(board: IntArray, side: Int): IntArray {
        val out = ArrayList<Int>(pits)
        for (i in pitsOf(side)) if (board[i] > 0) out.add(i)
        return out.toIntArray()
    }

    /** 走一步：返回 (新棋盘, 是否继续本方回合)。 */
    fun apply(board: IntArray, side: Int, pit: Int): Pair<IntArray, Boolean> {
        val b = board.copyOf()
        var s = b[pit]
        b[pit] = 0
        var i = pit
        while (s > 0) {
            i = next(i, side)
            b[i]++
            s--
        }
        val ownStore = if (side == 0) playerStore else aiStore
        if (i == ownStore) return b to true
        // 落在自己空坑 → 吃掉对面坑
        val myRange = pitsOf(side)
        if (i in myRange && b[i] == 1) {
            val opp = if (side == 0) (2 * pits - i) else (2 * pits - i)
            // 玩家坑 i 的对面 = 2*pits - i（0→12, 5→7）；电脑坑 i（7..12）的对面 = 2*pits - i（7→5, 12→0）
            if (opp in 0 until n && opp != playerStore && opp != aiStore && b[opp] > 0) {
                b[ownStore] += b[opp] + 1
                b[opp] = 0
                b[i] = 0
            }
        }
        return b to false
    }

    /** 一方坑全空即终局：另一方坑里的石子全部归其仓。返回 -1 未结束；0 玩家胜；1 电脑胜。 */
    fun result(board: IntArray): Int {
        val p0 = (0 until pits).sumOf { board[it] }
        val p1 = ((pits + 1) until (2 * pits + 1)).sumOf { board[it] }
        if (p0 == 0 || p1 == 0) {
            val a = board[playerStore] + p0
            val c = board[aiStore] + p1
            return if (a > c) 0 else if (c > a) 1 else 2
        }
        return -1
    }

    fun settle(board: IntArray): IntArray {
        val b = board.copyOf()
        b[playerStore] += (0 until pits).sumOf { b[it] }
        b[aiStore] += ((pits + 1) until (2 * pits + 1)).sumOf { b[it] }
        for (i in 0 until pits) b[i] = 0
        for (i in (pits + 1) until (2 * pits + 1)) b[i] = 0
        return b
    }
}

/** 播棋电脑棋手：Alpha-Beta（含连走）。等级 1..5。 */
class KalahAI(val level: Int, seed: Long = System.nanoTime()) {
    private val game = KalahGame()
    private val rng = Random(seed)
    private var deadline = 0L
    private var aborted = false

    fun chooseMove(board: IntArray, side: Int): Int {
        val mm = game.moves(board, side)
        if (mm.isEmpty()) return -1
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        val depth = when (level) { 2 -> 2; 3 -> 4; 4 -> 6; else -> 8 }
        val budget = when (level) { 2 -> 60; 3 -> 200; 4 -> 500; else -> 900 }
        deadline = System.nanoTime() + budget * 1_000_000L
        aborted = false
        var best = mm[0]
        var bestScore = -INF
        var alpha = -INF
        for (m in mm) {
            val (nb, again) = game.apply(board, side, m)
            val sc = if (again) -value(nb, side, depth - 1, -INF, -alpha) else -value(nb, 1 - side, depth - 1, -INF, -alpha)
            if (sc > bestScore) { bestScore = sc; best = m }
            if (sc > alpha) alpha = sc
            if (aborted) break
        }
        return best
    }

    private fun value(board: IntArray, side: Int, depth: Int, alpha0: Int, beta0: Int): Int {
        if ((System.nanoTime() and 511L) == 0L && System.nanoTime() > deadline) aborted = true
        if (aborted) return 0
        val r = game.result(board)
        if (r != -1) {
            val diff = board[game.playerStore] + (0 until 6).sumOf { board[it] } - board[game.aiStore] - (7 until 13).sumOf { board[it] }
            val sc = if (side == 0) diff else -diff
            return sc * 100 + if (r == side) 1000 else 0
        }
        if (depth <= 0) return evalFor(board, side)
        val mm = game.moves(board, side)
        var best = -INF
        var alpha = alpha0
        for (m in mm) {
            val (nb, again) = game.apply(board, side, m)
            val sc = if (again) value(nb, side, depth - 1, alpha, beta0) else -value(nb, 1 - side, depth - 1, -beta0, -alpha)
            if (sc > best) best = sc
            if (best > alpha) alpha = best
            if (alpha >= beta0 || aborted) break
        }
        return best
    }

    private fun evalFor(board: IntArray, side: Int): Int {
        var s = 0
        if (side == 0) {
            s += (board[6] - board[13]) * 10
            for (i in 0..5) s += board[i] * (if (i == 5) 3 else 2)
            for (i in 7..12) s -= board[i] * (if (i == 7) 3 else 2)
        } else {
            s += (board[13] - board[6]) * 10
            for (i in 7..12) s += board[i] * (if (i == 7) 3 else 2)
            for (i in 0..5) s -= board[i] * (if (i == 5) 3 else 2)
        }
        return s
    }

    companion object {
        const val INF = 1_000_000
    }
}