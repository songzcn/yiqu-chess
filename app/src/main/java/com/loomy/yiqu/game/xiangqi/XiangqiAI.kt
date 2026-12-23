package com.loomy.yiqu.game.xiangqi

import kotlin.random.Random

/**
 * 中国象棋电脑棋手：迭代加深 + Alpha-Beta 剪枝 + 静态搜索（吃子）+ 子力位置评估。
 * 等级 1..5：入门、初级、中级、高级、大师。
 */
class XiangqiAI(val level: Int, seed: Long = System.nanoTime()) {

    companion object {
        const val MATE = 100000
        const val INF = 1_000_000

        /** K, A, B, N, R, C, P */
        val VALUE = intArrayOf(0, 180, 180, 420, 900, 450, 100)

        private fun pst(vararg rows: IntArray): IntArray {
            val a = IntArray(90)
            for (r in 0 until 10) for (c in 0 until 9) a[r * 9 + c] = rows[r][c]
            return a
        }

        // 以下位置分表均以红方视角（row 0 = 对方底线，row 9 = 己方底线）书写，黑方按纵向镜像使用
        private val PST_PAWN = pst(
            intArrayOf(0, 3, 6, 9, 12, 9, 6, 3, 0),
            intArrayOf(18, 36, 56, 80, 120, 80, 56, 36, 18),
            intArrayOf(14, 26, 42, 60, 80, 60, 42, 26, 14),
            intArrayOf(10, 20, 30, 34, 40, 34, 30, 20, 10),
            intArrayOf(6, 12, 18, 18, 20, 18, 18, 12, 6),
            intArrayOf(2, 0, 8, 0, 8, 0, 8, 0, 2),
            intArrayOf(0, 0, -2, 0, 4, 0, -2, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
        )
        private val PST_HORSE = pst(
            intArrayOf(4, 8, 16, 12, 4, 12, 16, 8, 4),
            intArrayOf(4, 10, 28, 16, 8, 16, 28, 10, 4),
            intArrayOf(12, 14, 16, 20, 18, 20, 16, 14, 12),
            intArrayOf(8, 24, 18, 24, 20, 24, 18, 24, 8),
            intArrayOf(6, 16, 14, 18, 16, 18, 14, 16, 6),
            intArrayOf(4, 12, 16, 14, 12, 14, 16, 12, 4),
            intArrayOf(2, 6, 8, 6, 10, 6, 8, 6, 2),
            intArrayOf(4, 2, 8, 8, 4, 8, 8, 2, 4),
            intArrayOf(0, 2, 4, 4, -2, 4, 4, 2, 0),
            intArrayOf(0, -4, 0, 0, 0, 0, 0, -4, 0),
        )
        private val PST_CANNON = pst(
            intArrayOf(6, 4, 0, -10, -12, -10, 0, 4, 6),
            intArrayOf(2, 2, 0, -4, -14, -4, 0, 2, 2),
            intArrayOf(2, 2, 0, -10, -8, -10, 0, 2, 2),
            intArrayOf(0, 0, -2, 4, 10, 4, -2, 0, 0),
            intArrayOf(0, 0, 0, 2, 8, 2, 0, 0, 0),
            intArrayOf(-2, 0, 4, 2, 6, 2, 4, 0, -2),
            intArrayOf(0, 0, 0, 2, 4, 2, 0, 0, 0),
            intArrayOf(4, 0, 8, 6, 10, 6, 8, 0, 4),
            intArrayOf(0, 2, 4, 6, 6, 6, 4, 2, 0),
            intArrayOf(0, 0, 2, 6, 6, 6, 2, 0, 0),
        )
        private val PST_ROOK = pst(
            intArrayOf(14, 14, 12, 18, 16, 18, 12, 14, 14),
            intArrayOf(16, 20, 18, 24, 26, 24, 18, 20, 16),
            intArrayOf(12, 12, 12, 18, 18, 18, 12, 12, 12),
            intArrayOf(12, 18, 16, 22, 22, 22, 16, 18, 12),
            intArrayOf(12, 14, 12, 18, 18, 18, 12, 14, 12),
            intArrayOf(12, 16, 14, 20, 20, 20, 14, 16, 12),
            intArrayOf(6, 10, 8, 14, 14, 14, 8, 10, 6),
            intArrayOf(4, 8, 6, 14, 12, 14, 6, 8, 4),
            intArrayOf(8, 4, 8, 16, 8, 16, 8, 4, 8),
            intArrayOf(-2, 10, 6, 14, 12, 14, 6, 10, -2),
        )
        private val PST_KING = pst(
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, -2, -2, -2, 0, 0, 0),
            intArrayOf(0, 0, 0, 0, 1, 0, 0, 0, 0),
            intArrayOf(0, 0, 0, 2, 4, 2, 0, 0, 0),
        )
        private val PST_ADVISOR = IntArray(90).also {
            it[8 * 9 + 4] = 10
            it[9 * 9 + 3] = 2
            it[9 * 9 + 5] = 2
        }
        private val PST_ELEPHANT = IntArray(90).also {
            it[7 * 9 + 4] = 8
            it[5 * 9 + 2] = 4
            it[5 * 9 + 6] = 4
            it[9 * 9 + 2] = 2
            it[9 * 9 + 6] = 2
        }
    }

    private val board = IntArray(90)
    private val moveBufs = Array(72) { IntArray(256) }
    private val pseudoBufs = Array(72) { IntArray(256) }
    private val scoreBufs = Array(72) { IntArray(256) }
    private val killer1 = IntArray(72)
    private val killer2 = IntArray(72)
    private var nodes = 0
    private var deadlineNs = 0L
    private var aborted = false

    // 等级参数
    private val maxDepth: Int
    private val timeMs: Long
    private val noise: Int
    private val topK: Int
    private val randomChance: Double

    init {
        when (level) {
            1 -> { maxDepth = 1; timeMs = 300; noise = 130; topK = 4; randomChance = 0.22 }
            2 -> { maxDepth = 2; timeMs = 500; noise = 45; topK = 2; randomChance = 0.06 }
            3 -> { maxDepth = 3; timeMs = 700; noise = 12; topK = 1; randomChance = 0.0 }
            4 -> { maxDepth = 7; timeMs = 1400; noise = 0; topK = 1; randomChance = 0.0 }
            else -> { maxDepth = 9; timeMs = 2600; noise = 0; topK = 1; randomChance = 0.0 }
        }
    }

    private val rng = Random(seed)

    // ---------------------------------------------------------------- 评估

    private fun pstValue(side: Int, kind: Int, idx: Int): Int {
        val table = when (kind) {
            XiangqiRules.KING -> PST_KING
            XiangqiRules.ADVISOR -> PST_ADVISOR
            XiangqiRules.ELEPHANT -> PST_ELEPHANT
            XiangqiRules.HORSE -> PST_HORSE
            XiangqiRules.ROOK -> PST_ROOK
            XiangqiRules.CANNON -> PST_CANNON
            else -> PST_PAWN
        }
        if (side == XiangqiRules.RED) return table[idx]
        val r = idx / 9
        val c = idx % 9
        return table[(9 - r) * 9 + c]
    }

    /** 返回红方视角的静态评分。 */
    private fun evaluate(): Int {
        var s = 0
        for (i in 0 until 90) {
            val p = board[i]
            if (p == 0) continue
            val side = XiangqiRules.sideOf(p)
            val k = XiangqiRules.kindOf(p)
            val v = VALUE[k] + pstValue(side, k, i)
            if (side == XiangqiRules.RED) s += v else s -= v
        }
        return s
    }

    private fun evalFor(side: Int): Int = if (side == XiangqiRules.RED) evaluate() else -evaluate()

    // ---------------------------------------------------------------- 搜索

    private fun timeUp(): Boolean {
        if (aborted) return true
        if ((nodes and 511) == 0 && System.nanoTime() > deadlineNs) aborted = true
        return aborted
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

    private fun scoreMove(move: Int, ply: Int): Int {
        val to = XiangqiRules.toOf(move)
        val victimCode = board[to]
        if (victimCode != 0) {
            val victim = VALUE[XiangqiRules.kindOf(victimCode)]
            val attacker = VALUE[XiangqiRules.kindOf(board[XiangqiRules.fromOf(move)])]
            return 100000 + victim * 8 - attacker
        }
        if (move == killer1[ply]) return 90000
        if (move == killer2[ply]) return 89000
        return 0
    }

    private fun quiesce(side: Int, alphaIn: Int, betaIn: Int, ply: Int, qd: Int): Int {
        nodes++
        if (timeUp()) return 0
        val inCheck = XiangqiRules.inCheck(board, side)
        var alpha = alphaIn
        if (!inCheck) {
            val stand = evalFor(side)
            if (stand >= betaIn) return stand
            if (stand > alpha) alpha = stand
            if (qd >= 6) return alpha
        } else if (qd >= 9) {
            return evalFor(side)
        }
        if (ply >= 70) return evalFor(side)

        val pseudo = moveBufs[ply]
        val scores = scoreBufs[ply]
        val nAll = XiangqiRules.genLegal(board, side, pseudo, pseudoBufs[ply])
        var n = 0
        // 只保留吃子着法（被将军时保留全部合法着法）
        for (i in 0 until nAll) {
            val mv = pseudo[i]
            if (!inCheck && board[XiangqiRules.toOf(mv)] == 0) continue
            pseudo[n] = mv
            scores[n] = scoreMove(mv, ply)
            n++
        }
        if (n == 0) return if (inCheck) -MATE + ply else alpha
        sortMoves(pseudo, scores, n)
        var best = -INF
        for (i in 0 until n) {
            val mv = pseudo[i]
            val captured = XiangqiRules.makeMove(board, mv)
            val sc = -quiesce(1 - side, -betaIn, -alpha, ply + 1, qd + 1)
            XiangqiRules.unmakeMove(board, mv, captured)
            if (aborted) return 0
            if (sc > best) best = sc
            if (sc > alpha) {
                alpha = sc
                if (alpha >= betaIn) break
            }
        }
        return best
    }

    private fun alphaBeta(side: Int, depth: Int, alphaIn: Int, betaIn: Int, ply: Int): Int {
        nodes++
        if (timeUp()) return 0
        if (depth <= 0) return quiesce(side, alphaIn, betaIn, ply, 0)
        if (ply >= 70) return evalFor(side)

        val moves = moveBufs[ply]
        val n = XiangqiRules.genLegal(board, side, moves, pseudoBufs[ply])
        if (n == 0) return -MATE + ply // 将死或困毙均判负

        val scores = scoreBufs[ply]
        for (i in 0 until n) scores[i] = scoreMove(moves[i], ply)
        sortMoves(moves, scores, n)

        var alpha = alphaIn
        for (i in 0 until n) {
            val mv = moves[i]
            val captured = XiangqiRules.makeMove(board, mv)
            val sc = -alphaBeta(1 - side, depth - 1, -betaIn, -alpha, ply + 1)
            XiangqiRules.unmakeMove(board, mv, captured)
            if (aborted) return 0
            if (sc >= betaIn) {
                if (captured == 0) {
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

    /**
     * 为 side 选择一步棋；没有合法着法时返回 -1。
     * @param avoid 不希望选择的着法（用于“换一步”之类场景，可留空）
     */
    fun chooseMove(boardIn: IntArray, side: Int, avoid: IntArray? = null): Int {
        boardIn.copyInto(board)
        nodes = 0
        aborted = false
        for (i in 0 until 72) {
            killer1[i] = 0
            killer2[i] = 0
        }
        deadlineNs = System.nanoTime() + timeMs * 1_000_000L

        val rootMoves = IntArray(256)
        val n = XiangqiRules.genLegal(board, side, rootMoves)
        if (n == 0) return -1
        val candidates = ArrayList<Int>(n)
        for (i in 0 until n) {
            val mv = rootMoves[i]
            if (avoid != null && avoid.contains(mv)) continue
            candidates.add(mv)
        }
        if (candidates.isEmpty()) {
            for (i in 0 until n) candidates.add(rootMoves[i])
        }

        // 入门、初级：给每个着法一个带噪声的评分，再在前几名中挑选
        if (level <= 2) {
            val k = candidates.size
            val sc = IntArray(k)
            for (i in 0 until k) {
                val mv = candidates[i]
                val captured = XiangqiRules.makeMove(board, mv)
                val s = -alphaBeta(1 - side, maxDepth - 1, -INF, INF, 1)
                XiangqiRules.unmakeMove(board, mv, captured)
                sc[i] = if (aborted) -INF / 2 else s
            }
            if (randomChance > 0 && rng.nextDouble() < randomChance) {
                return candidates[rng.nextInt(k)]
            }
            val order = (0 until k).sortedByDescending { sc[it] }
            val top = minOf(topK, k)
            val bestScore = sc[order[0]]
            val pool = ArrayList<Int>()
            for (i in 0 until top) {
                val idx = order[i]
                if (i == 0 || sc[idx] >= bestScore - noise) pool.add(candidates[idx])
            }
            return pool[rng.nextInt(pool.size)]
        }

        // 中高级：迭代加深，根节点 Alpha-Beta
        var ordered = candidates.toIntArray()
        var bestMove = ordered[0]
        var bestScore = -INF
        val k = ordered.size

        for (d in 1..maxDepth) {
            var alpha = -INF
            var iterBest = -1
            var iterBestScore = -INF
            val iterScores = IntArray(k) { -INF }
            for (i in 0 until k) {
                val mv = ordered[i]
                val captured = XiangqiRules.makeMove(board, mv)
                val sc = -alphaBeta(1 - side, d - 1, -INF, -alpha, 1)
                XiangqiRules.unmakeMove(board, mv, captured)
                if (aborted) break
                iterScores[i] = sc
                if (sc > iterBestScore) {
                    iterBestScore = sc
                    iterBest = mv
                    alpha = maxOf(alpha, sc)
                }
            }
            if (aborted) {
                if (d == 1 && iterBest != -1) bestMove = iterBest
                break
            }
            bestMove = iterBest
            bestScore = iterBestScore
            // 按本层得分重排着法（下一层优先搜索好着法）
            val idx = (0 until k).sortedByDescending { iterScores[it] }
            val newOrdered = IntArray(k)
            for (j in 0 until k) newOrdered[j] = ordered[idx[j]]
            ordered = newOrdered
            if (bestScore >= MATE - 100 || bestScore <= -MATE + 100) break
        }
        return bestMove
    }
}