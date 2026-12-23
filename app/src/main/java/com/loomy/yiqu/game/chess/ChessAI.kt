package com.loomy.yiqu.game.chess

import kotlin.random.Random

/**
 * 国际象棋电脑棋手：迭代加深 + Alpha-Beta 剪枝 + 吃子静态搜索 + 子力/位置评估。
 * 等级 1..5：入门、初级、中级、高级、大师。
 */
class ChessAI(val level: Int, seed: Long = System.nanoTime()) {
    companion object {
        const val MATE = 100000
        const val INF = 1_000_000
        /** K, Q, R, B, N, P */
        val VALUE = intArrayOf(0, 900, 500, 330, 320, 100)

        private fun table(vararg rows: IntArray): IntArray {
            val a = IntArray(64)
            for (r in 0..7) for (c in 0..7) a[r * 8 + c] = rows[r][c]
            return a
        }

        // 以下位置表为白方视角（row 0 = 对方底线），黑方纵向镜像使用
        private val PST_PAWN = table(
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(50, 50, 50, 50, 50, 50, 50, 50),
            intArrayOf(10, 10, 20, 30, 30, 20, 10, 10),
            intArrayOf(5, 5, 10, 25, 25, 10, 5, 5),
            intArrayOf(0, 0, 0, 20, 20, 0, 0, 0),
            intArrayOf(5, -5, -10, 0, 0, -10, -5, 5),
            intArrayOf(5, 10, 10, -20, -20, 10, 10, 5),
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0),
        )
        private val PST_KNIGHT = table(
            intArrayOf(-50, -40, -30, -30, -30, -30, -40, -50),
            intArrayOf(-40, -20, 0, 5, 5, 0, -20, -40),
            intArrayOf(-30, 0, 10, 15, 15, 10, 0, -30),
            intArrayOf(-30, 5, 15, 20, 20, 15, 5, -30),
            intArrayOf(-30, 0, 15, 20, 20, 15, 0, -30),
            intArrayOf(-30, 5, 10, 15, 15, 10, 5, -30),
            intArrayOf(-40, -20, 0, 0, 0, 0, -20, -40),
            intArrayOf(-50, -40, -30, -30, -30, -30, -40, -50),
        )
        private val PST_BISHOP = table(
            intArrayOf(-20, -10, -10, -10, -10, -10, -10, -20),
            intArrayOf(-10, 0, 0, 0, 0, 0, 0, -10),
            intArrayOf(-10, 0, 5, 10, 10, 5, 0, -10),
            intArrayOf(-10, 5, 5, 10, 10, 5, 5, -10),
            intArrayOf(-10, 0, 10, 10, 10, 10, 0, -10),
            intArrayOf(-10, 10, 10, 10, 10, 10, 10, -10),
            intArrayOf(-10, 5, 0, 0, 0, 0, 5, -10),
            intArrayOf(-20, -10, -10, -10, -10, -10, -10, -20),
        )
        private val PST_ROOK = table(
            intArrayOf(0, 0, 0, 0, 0, 0, 0, 0),
            intArrayOf(5, 10, 10, 10, 10, 10, 10, 5),
            intArrayOf(-5, 0, 0, 0, 0, 0, 0, -5),
            intArrayOf(-5, 0, 0, 0, 0, 0, 0, -5),
            intArrayOf(-5, 0, 0, 0, 0, 0, 0, -5),
            intArrayOf(-5, 0, 0, 0, 0, 0, 0, -5),
            intArrayOf(-5, 0, 0, 0, 0, 0, 0, -5),
            intArrayOf(0, 0, 0, 5, 5, 0, 0, 0),
        )
        private val PST_QUEEN = table(
            intArrayOf(-20, -10, -10, -5, -5, -10, -10, -20),
            intArrayOf(-10, 0, 0, 0, 0, 0, 0, -10),
            intArrayOf(-10, 0, 5, 5, 5, 5, 0, -10),
            intArrayOf(-5, 0, 5, 5, 5, 5, 0, -5),
            intArrayOf(0, 0, 5, 5, 5, 5, 0, -5),
            intArrayOf(-10, 5, 5, 5, 5, 5, 0, -10),
            intArrayOf(-10, 0, 5, 0, 0, 0, 0, -10),
            intArrayOf(-20, -10, -10, -5, -5, -10, -10, -20),
        )
        private val PST_KING_MID = table(
            intArrayOf(-30, -40, -40, -50, -50, -40, -40, -30),
            intArrayOf(-30, -40, -40, -50, -50, -40, -40, -30),
            intArrayOf(-30, -40, -40, -50, -50, -40, -40, -30),
            intArrayOf(-30, -40, -40, -50, -50, -40, -40, -30),
            intArrayOf(-20, -30, -30, -40, -40, -30, -30, -20),
            intArrayOf(-10, -20, -20, -20, -20, -20, -20, -10),
            intArrayOf(20, 20, 0, 0, 0, 0, 20, 20),
            intArrayOf(20, 30, 10, 0, 0, 10, 30, 20),
        )
        private val PST_KING_END = table(
            intArrayOf(-50, -30, -30, -30, -30, -30, -30, -50),
            intArrayOf(-30, -30, 0, 0, 0, 0, -30, -30),
            intArrayOf(-30, -10, 20, 30, 30, 20, -10, -30),
            intArrayOf(-30, -10, 30, 40, 40, 30, -10, -30),
            intArrayOf(-30, -10, 30, 40, 40, 30, -10, -30),
            intArrayOf(-30, -10, 20, 30, 30, 20, -10, -30),
            intArrayOf(-30, -30, 0, 0, 0, 0, -30, -30),
            intArrayOf(-50, -30, -30, -30, -30, -30, -30, -50),
        )
    }

    private var work: ChessPosition? = null
    private val moveBufs = Array(64) { IntArray(256) }
    private val scratchBufs = Array(64) { IntArray(256) }
    private val killer1 = IntArray(64)
    private val killer2 = IntArray(64)
    private var nodes = 0
    private var deadlineNs = 0L
    private var aborted = false
    private val rng = Random(seed)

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

    /** side 视角的静态评分。 */
    private fun evaluate(p: ChessPosition): Int {
        val board = p.board
        var s = 0
        var phaseMaterial = 0
        for (i in 0..63) {
            val code = board[i]
            if (code == 0) continue
            val side = ChessRules.sideOf(code)
            val kind = ChessRules.kindOf(code)
            if (kind != ChessRules.KING && kind != ChessRules.PAWN) phaseMaterial += VALUE[kind]
        }
        val endgame = phaseMaterial <= 1300
        for (i in 0..63) {
            val code = board[i]
            if (code == 0) continue
            val side = ChessRules.sideOf(code)
            val kind = ChessRules.kindOf(code)
            val mirrored = if (side == ChessRules.WHITE) i else (7 - (i ushr 3)) * 8 + (i and 7)
            val bonus = when (kind) {
                ChessRules.PAWN -> PST_PAWN[mirrored]
                ChessRules.KNIGHT -> PST_KNIGHT[mirrored]
                ChessRules.BISHOP -> PST_BISHOP[mirrored]
                ChessRules.ROOK -> PST_ROOK[mirrored]
                ChessRules.QUEEN -> PST_QUEEN[mirrored]
                else -> if (endgame) PST_KING_END[mirrored] else PST_KING_MID[mirrored]
            }
            val v = VALUE[kind] + bonus
            if (side == ChessRules.WHITE) s += v else s -= v
        }
        // 双象加成
        val wb = countPiece(board, ChessRules.WHITE, ChessRules.BISHOP)
        val bb = countPiece(board, ChessRules.BLACK, ChessRules.BISHOP)
        if (wb >= 2) s += 30
        if (bb >= 2) s -= 30
        return if (p.side == ChessRules.WHITE) s else -s
    }

    private fun countPiece(board: IntArray, side: Int, kind: Int): Int {
        val code = ChessRules.makePiece(side, kind)
        var n = 0
        for (i in 0..63) if (board[i] == code) n++
        return n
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

    private fun scoreMove(p: ChessPosition, mv: Int, ply: Int): Int {
        val to = ChessRules.toOf(mv)
        val victim = p.board[to]
        var s = 0
        if (victim != 0) {
            val att = p.board[ChessRules.fromOf(mv)]
            s = 100000 + VALUE[ChessRules.kindOf(victim)] * 8 - VALUE[ChessRules.kindOf(att)]
        }
        if (ChessRules.promoOf(mv) >= 0) s += 90000 + VALUE[ChessRules.promoOf(mv)]
        if (ChessRules.isEnPassant(mv)) s += 100000 + 100 * 8
        if (s == 0) {
            if (mv == killer1[ply]) s = 80000
            else if (mv == killer2[ply]) s = 79000
        }
        return s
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
            if (qd >= 6) return alpha
        } else if (qd >= 8) {
            return evaluate(p)
        }
        if (ply >= 60) return evaluate(p)
        val moves = moveBufs[ply]
        val nAll = p.genLegal(moves, scratchBufs[ply])
        if (nAll == 0) return if (inCheck) -MATE + ply else alpha
        val scores = scratchBufs[ply] // reuse after genLegal finished
        var n = 0
        for (i in 0 until nAll) {
            val mv = moves[i]
            val to = ChessRules.toOf(mv)
            if (!inCheck && p.board[to] == 0 && !ChessRules.isEnPassant(mv) && ChessRules.promoOf(mv) < 0) continue
            moves[n] = mv
            scores[n] = scoreMove(p, mv, ply)
            n++
        }
        if (n == 0) return alpha
        sortMoves(moves, scores, n)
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
        if (ply >= 60) return evaluate(p)
        val moves = moveBufs[ply]
        val scratch = scratchBufs[ply]
        val n = p.genLegal(moves, scratch)
        if (n == 0) return if (p.inCheck()) -MATE + ply else 0 // 将死或逼和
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
                if (ChessRules.toOf(mv).let { p.board[it] } == 0) {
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

    /** 为当前局面（p.side 行棋）选择一步合法着法。 */
    fun chooseMove(input: ChessPosition): Int {
        val p = input.clone()
        work = p
        nodes = 0
        aborted = false
        for (i in 0 until 64) {
            killer1[i] = 0
            killer2[i] = 0
        }
        deadlineNs = System.nanoTime() + timeMs * 1_000_000L
        val rootMoves = IntArray(256)
        val scratch = IntArray(256)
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

    /** 评估当前局面（供测试/调试用）。 */
    fun evalForTest(input: ChessPosition): Int = evaluate(input)
}