package com.loomy.yiqu.game.dsq

import kotlin.math.abs
import kotlin.random.Random

/**
 * 斗兽棋电脑棋手（蓝方，位于上方，执后手）。
 * 迭代加深 + Alpha-Beta 剪枝 + 子力/推进度评估；等级 1..5：入门、初级、中级、高级、大师。
 */
class DsqAI(val level: Int, seed: Long = System.nanoTime()) {
    companion object {
        const val MATE = 50000
        const val INF = 1_000_000
        /** 下标为兽种（1..8）：鼠猫狗狼豹虎狮象 */
        val VALUE = intArrayOf(0, 30, 15, 20, 25, 32, 45, 50, 42)
    }

    private val rng = Random(seed)
    private var work: DsqPosition? = null
    private lateinit var workBoard: IntArray
    private val moveBufs = Array(32) { IntArray(64) }
    private var nodes = 0
    private var deadlineNs = 0L
    private var aborted = false

    private val maxDepth: Int
    private val timeMs: Long
    private val noise: Int
    private val topK: Int
    private val randomChance: Double

    init {
        when (level) {
            1 -> { maxDepth = 1; timeMs = 200; noise = 10; topK = 4; randomChance = 0.22 }
            2 -> { maxDepth = 2; timeMs = 300; noise = 4; topK = 2; randomChance = 0.05 }
            3 -> { maxDepth = 3; timeMs = 450; noise = 1; topK = 1; randomChance = 0.0 }
            4 -> { maxDepth = 5; timeMs = 800; noise = 0; topK = 1; randomChance = 0.0 }
            else -> { maxDepth = 8; timeMs = 1500; noise = 0; topK = 1; randomChance = 0.0 }
        }
    }

    private fun timeUp(): Boolean {
        if (aborted) return true
        if ((nodes and 255) == 0 && System.nanoTime() > deadlineNs) aborted = true
        return aborted
    }

    /** 为当前局面（p.side 行棋）的静态评分。 */
    private fun evaluate(p: DsqPosition): Int {
        val board = p.board
        var s = 0
        for (i in 0..62) {
            val code = board[i]
            if (code == 0) continue
            val side = DsqRules.sideOf(code)
            val rank = DsqRules.rankOf(code)
            var v = VALUE[rank] * 10
            val r = i / 7
            val c = i % 7
            val target = if (side == 0) DsqRules.DEN_TOP else DsqRules.DEN_BOTTOM
            val dist = abs(r - target / 7) + abs(c - target % 7)
            v += (16 - dist).coerceAtLeast(0) * 3
            // 站在对方陷阱里危险
            if (!DsqRules.isDenOf(side, i) && DsqRules.isTrapOf(1 - side, i)) v -= 25
            // 己方兽穴附近有敌子则危险（被威胁的粗略惩罚）
            s += if (side == 0) v else -v
        }
        return if (p.side == 0) s else -s
    }

    /** 走一步并返回：对 mover 而言的“立即获胜”标志 + 被吃棋子，用于搜索内 make/unmake。 */
    private fun searchMake(p: DsqPosition, mv: Int): Int {
        val mover = p.side
        val to = mv and 63
        val captured = DsqRules.makeMove(p.board, mv)
        p.side = 1 - mover
        p.moveNumber++
        return if (DsqRules.isEnemyDen(mover, to)) 2 else if (captured != 0) 1 else 0
    }

    private fun searchUnmake(p: DsqPosition, mv: Int, captured: Int) {
        p.side = 1 - p.side
        p.moveNumber--
        DsqRules.unmakeMove(p.board, mv, captured)
    }

    private fun negamax(depth: Int, alphaIn: Int, betaIn: Int, ply: Int): Int {
        val p = work!!
        nodes++
        if (timeUp()) return 0
        val moves = moveBufs[if (ply < 32) ply else 31]
        val flags = BooleanArray(64)
        val n = DsqRules.genMoves(p.board, p.side, moves, flags)
        if (n == 0) return -MATE + ply
        if (depth <= 0) {
            // 静态搜索之前先看有没有“进入兽穴”的一步制胜
            for (i in 0 until n) if (flags[i]) return MATE - ply
            return evaluate(p)
        }
        // 排序：吃子优先、进兽穴最先
        val scores = IntArray(n)
        for (i in 0 until n) {
            val mv = moves[i]
            val to = mv and 63
            val t = p.board[to]
            scores[i] = when {
                flags[i] -> 100000
                t != 0 -> 10000 + VALUE[DsqRules.rankOf(t)] * 10 - VALUE[DsqRules.rankOf(p.board[mv ushr 6])] * 2
                else -> 0
            }
        }
        for (i in 1 until n) {
            val mv = moves[i]; val sc = scores[i]; var j = i - 1
            while (j >= 0 && scores[j] < sc) { moves[j + 1] = moves[j]; scores[j + 1] = scores[j]; j-- }
            moves[j + 1] = mv; scores[j + 1] = sc
        }
        var alpha = alphaIn
        for (i in 0 until n) {
            val mv = moves[i]
            val captured = DsqRules.makeMove(p.board, mv)
            val mover = p.side
            val to = mv and 63
            p.side = 1 - mover
            var sc: Int
            if (DsqRules.isEnemyDen(mover, to)) {
                sc = MATE - ply - 1
            } else {
                sc = -negamax(depth - 1, -betaIn, -alpha, ply + 1)
            }
            p.side = mover
            DsqRules.unmakeMove(p.board, mv, captured)
            if (aborted) return 0
            if (sc >= betaIn) return sc
            if (sc > alpha) alpha = sc
        }
        return alpha
    }

    /** 为当前局面（p.side 行棋）选择一步合法着法。 */
    fun chooseMove(input: DsqPosition): Int {
        val p = input.clone()
        work = p
        nodes = 0
        aborted = false
        deadlineNs = System.nanoTime() + timeMs * 1_000_000L
        val rootMoves = IntArray(64)
        val flags = BooleanArray(64)
        val n = DsqRules.genMoves(p.board, p.side, rootMoves, flags)
        if (n == 0) return -1
        // 能一步进兽穴就直接进
        for (i in 0 until n) if (flags[i]) return rootMoves[i]
        if (randomChance > 0 && rng.nextDouble() < randomChance) return rootMoves[rng.nextInt(n)]

        val bestScores = IntArray(n) { -INF }
        var ordered = rootMoves.copyOf(n)
        for (d in 1..maxDepth) {
            var alpha = -INF
            var iterBest = -1
            var iterBestScore = -INF
            val iterScores = IntArray(n) { -INF }
            for (i in 0 until n) {
                val mv = ordered[i]
                val mover = p.side
                val captured = DsqRules.makeMove(p.board, mv)
                p.side = 1 - mover
                val sc = -negamax(d - 1, -INF, -alpha, 1)
                p.side = mover
                DsqRules.unmakeMove(p.board, mv, captured)
                if (aborted) break
                iterScores[i] = sc
                if (sc > iterBestScore) {
                    iterBestScore = sc
                    iterBest = mv
                    if (sc > alpha) alpha = sc
                }
            }
            if (aborted) break
            val idx = (0 until n).sortedByDescending { iterScores[it] }
            ordered = IntArray(n) { ordered[idx[it]] }
            for (i in 0 until n) bestScores[i] = iterScores[idx[i]]
        }
        if (level <= 2) {
            // 带噪声从前几名中挑选
            val sc = IntArray(n)
            for (i in 0 until n) {
                val mv = ordered[i]
                val mover = p.side
                val captured = DsqRules.makeMove(p.board, mv)
                p.side = 1 - mover
                val s = -negamax(maxDepth - 1, -INF, INF, 1)
                p.side = mover
                DsqRules.unmakeMove(p.board, mv, captured)
                sc[i] = if (aborted) -INF / 2 else s + (rng.nextDouble() * 2 - 1).toInt() * noise / 2
            }
            val order = (0 until n).sortedByDescending { sc[it] }
            val top = sc[order[0]]
            val pool = (0 until minOf(topK, n)).filter { it == 0 || sc[order[it]] >= top - noise * 2 }.map { ordered[order[it]] }
            return pool[rng.nextInt(pool.size)]
        }
        // 高难度：返回迭代加深找到的最佳着法
        val order = (0 until n).sortedByDescending { bestScores[it] }
        return ordered[order[0]]
    }
}
