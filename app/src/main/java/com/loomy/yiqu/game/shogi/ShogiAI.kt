package com.loomy.yiqu.game.shogi

import kotlin.random.Random

/**
 * 日本将棋电脑棋手：迭代加深 + Alpha-Beta 剪枝 + 吃子静态搜索 + 子力/持驹/位置评估。
 * 等级 1..5：入门、初级、中级、高级、大师。
 */
class ShogiAI(val level: Int, seed: Long = System.nanoTime()) {
    companion object {
        const val MATE = 100000
        const val INF = 1_000_000

        /** 棋盘上的棋子价值（下标为棋子种类 0..13） */
        val VALUE = intArrayOf(100, 300, 350, 500, 600, 800, 1000, 0, 600, 600, 600, 600, 1200, 1500)
        /** 持驹价值（下标 P,L,N,S,G,B,R） */
        val HAND_VALUE = intArrayOf(110, 320, 380, 520, 620, 850, 1050)
    }

    private val rng = Random(seed)
    private var work: ShogiPosition? = null
    private val moveBufs = Array(64) { IntArray(600) }
    private val scratchBufs = Array(64) { IntArray(600) }
    private val killer1 = IntArray(64)
    private val killer2 = IntArray(64)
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
            1 -> { maxDepth = 1; timeMs = 300; noise = 130; topK = 4; randomChance = 0.22 }
            2 -> { maxDepth = 2; timeMs = 500; noise = 45; topK = 2; randomChance = 0.06 }
            3 -> { maxDepth = 3; timeMs = 800; noise = 12; topK = 1; randomChance = 0.0 }
            4 -> { maxDepth = 6; timeMs = 1400; noise = 0; topK = 1; randomChance = 0.0 }
            else -> { maxDepth = 9; timeMs = 2600; noise = 0; topK = 1; randomChance = 0.0 }
        }
    }

    private fun timeUp(): Boolean {
        if (aborted) return true
        if ((nodes and 511) == 0 && System.nanoTime() > deadlineNs) aborted = true
        return aborted
    }

    private fun posBonus(type: Int, side: Int, sq: Int): Int {
        val r = sq / 9
        val rr = if (side == 0) r else 8 - r // 距离对方底线的行（0 = 对方底线）
        return when (type) {
            ShogiRules.P -> {
                var b = 0
                if (rr <= 6) b += (6 - rr) * 10
                if (rr <= 2) b += 40
                b
            }
            ShogiRules.PP, ShogiRules.PL, ShogiRules.PN, ShogiRules.PS -> if (rr <= 2) 50 else 0
            ShogiRules.S, ShogiRules.N, ShogiRules.L -> if (rr <= 2) 25 else 0
            ShogiRules.R, ShogiRules.PR, ShogiRules.B, ShogiRules.PB -> if (rr <= 4) 15 else 0
            else -> 0
        }
    }

    private fun evaluate(p: ShogiPosition): Int {
        var s = 0
        val board = p.board
        for (i in 0..80) {
            val code = board[i]
            if (code == 0) continue
            val side = ShogiRules.sideOf(code)
            val type = ShogiRules.typeOf(code)
            val v = VALUE[type] + posBonus(type, side, i)
            if (side == 0) s += v else s -= v
        }
        for (h in 0 until ShogiRules.HAND_TYPES) {
            s += HAND_VALUE[h] * (p.hand[0][h] - p.hand[1][h])
        }
        // 王的安全：待在底线附近有加分
        val k0 = ShogiRules.findKing(board, 0)
        val k1 = ShogiRules.findKing(board, 1)
        if (k0 >= 0) {
            val r = k0 / 9
            s += if (r == 8) 30 else if (r == 7) 18 else if (r == 6) 6 else 0
        }
        if (k1 >= 0) {
            val r = k1 / 9
            s -= if (r == 0) 30 else if (r == 1) 18 else if (r == 2) 6 else 0
        }
        return if (p.side == 0) s else -s
    }

    private fun sortMoves(moves: IntArray, scores: IntArray, n: Int) {
        for (i in 1 until n) {
            val mv = moves[i]
            val sc = scores[i]
            var j = i - 1
            while (j >= 0 && scores[j] < sc) {
                moves[j + 1] = moves[j]
                scores[j + 1] = scores[j]
                j--
            }
            moves[j + 1] = mv
            scores[j + 1] = sc
        }
    }

    private fun scoreMove(p: ShogiPosition, mv: Int, ply: Int): Int {
        val to = ShogiRules.toOf(mv)
        val from = ShogiRules.fromOf(mv)
        if (from >= 81) {
            val hi = from - 81
            val t = when (hi) { 0 -> ShogiRules.P; 1 -> ShogiRules.L; 2 -> ShogiRules.N; 3 -> ShogiRules.S; 4 -> ShogiRules.G; 5 -> ShogiRules.B; else -> ShogiRules.R }
            return 20000 + VALUE[t]
        }
        val victim = p.board[to]
        if (victim != 0) {
            val att = p.board[from]
            return 100000 + VALUE[ShogiRules.typeOf(victim)] * 8 - VALUE[ShogiRules.typeOf(att)]
        }
        if (ShogiRules.isPromote(mv)) return 90000
        if (mv == killer1[ply]) return 80000
        if (mv == killer2[ply]) return 79000
        return 0
    }

    private fun quiesce(alphaIn: Int, betaIn: Int, ply: Int, qd: Int): Int {
        val p = work!!
        nodes++
        if (timeUp()) return 0
        val inCheck = p.inCheck()
        var alpha = alphaIn
        if (!inCheck) {
            val stand = evaluate(p)
            if (stand >= betaIn) return stand
            if (stand > alpha) alpha = stand
            if (qd >= 4) return alpha
        } else if (qd >= 6) {
            return evaluate(p)
        }
        if (ply >= 56) return evaluate(p)
        val moves = moveBufs[ply]
        val scratch = scratchBufs[ply]
        val nAll = p.genLegal(moves, scratch)
        if (nAll == 0) return -MATE + ply
        var n = 0
        for (i in 0 until nAll) {
            val mv = moves[i]
            val to = ShogiRules.toOf(mv)
            if (!inCheck && p.board[to] == 0) continue
            moves[n] = mv
            scratch[n] = scoreMove(p, mv, ply)
            n++
        }
        if (n == 0) return alpha
        sortMoves(moves, scratch, n)
        var best = -INF
        for (i in 0 until n) {
            val mv = moves[i]
            val undo = p.makeMove(mv)
            val sc = -quiesce(-betaIn, -alpha, ply + 1, qd + 1)
            p.unmakeMove(mv, undo)
            if (aborted) return 0
            if (sc > best) best = sc
            if (sc > alpha) {
                alpha = sc
                if (alpha >= betaIn) break
            }
        }
        return best
    }

    private fun alphaBeta(depth: Int, alphaIn: Int, betaIn: Int, ply: Int): Int {
        val p = work!!
        nodes++
        if (timeUp()) return 0
        if (depth <= 0) return quiesce(alphaIn, betaIn, ply, 0)
        if (ply >= 56) return evaluate(p)
        val moves = moveBufs[ply]
        val scratch = scratchBufs[ply]
        val n = p.genLegal(moves, scratch)
        if (n == 0) return -MATE + ply // 将棋无子可动即负
        val scores = IntArray(n)
        for (i in 0 until n) scores[i] = scoreMove(p, moves[i], ply)
        sortMoves(moves, scores, n)
        var alpha = alphaIn
        for (i in 0 until n) {
            val mv = moves[i]
            val undo = p.makeMove(mv)
            val sc = -alphaBeta(depth - 1, -betaIn, -alpha, ply + 1)
            p.unmakeMove(mv, undo)
            if (aborted) return 0
            if (sc >= betaIn) {
                val to = ShogiRules.toOf(mv)
                if (p.board[to] == 0) {
                    if (killer1[ply] != mv) {
                        killer2[ply] = killer1[ply]
                        killer1[ply] = mv
                    }
                }
                return sc
            }
            if (sc > alpha) alpha = sc
        }
        return alpha
    }

    fun chooseMove(input: ShogiPosition): Int {
        val p = input.clone()
        work = p
        nodes = 0
        aborted = false
        for (i in 0 until 64) {
            killer1[i] = 0
            killer2[i] = 0
        }
        deadlineNs = System.nanoTime() + timeMs * 1_000_000L
        val rootMoves = IntArray(600)
        val scratch = IntArray(600)
        val n = p.genLegal(rootMoves, scratch)
        if (n == 0) return -1
        val candidates = IntArray(n) { rootMoves[it] }
        if (level <= 2) {
            val sc = IntArray(n)
            for (i in 0 until n) {
                val mv = candidates[i]
                val undo = p.makeMove(mv)
                val s = -alphaBeta(maxDepth - 1, -INF, INF, 1)
                p.unmakeMove(mv, undo)
                sc[i] = if (aborted) -INF / 2 else s
            }
            if (randomChance > 0 && rng.nextDouble() < randomChance) return candidates[rng.nextInt(n)]
            val order = (0 until n).sortedByDescending { sc[it] }
            val bestScore = sc[order[0]]
            val pool = ArrayList<Int>()
            for (i in 0 until minOf(topK, n)) {
                val idx = order[i]
                if (i == 0 || sc[idx] >= bestScore - noise) pool.add(candidates[idx])
            }
            return pool[rng.nextInt(pool.size)]
        }
        var ordered = candidates
        var bestMove = ordered[0]
        for (d in 1..maxDepth) {
            var alpha = -INF
            var iterBest = -1
            var iterBestScore = -INF
            val iterScores = IntArray(n) { -INF }
            for (i in 0 until n) {
                val mv = ordered[i]
                val undo = p.makeMove(mv)
                val sc = -alphaBeta(d - 1, -INF, -alpha, 1)
                p.unmakeMove(mv, undo)
                if (aborted) break
                iterScores[i] = sc
                if (sc > iterBestScore) {
                    iterBestScore = sc
                    iterBest = mv
                    if (sc > alpha) alpha = sc
                }
            }
            if (aborted) {
                if (d == 1 && iterBest != -1) bestMove = iterBest
                break
            }
            bestMove = iterBest
            val idx = (0 until n).sortedByDescending { iterScores[it] }
            ordered = IntArray(n) { ordered[idx[it]] }
            if (iterBestScore >= MATE - 100 || iterBestScore <= -MATE + 100) break
        }
        return bestMove
    }
}