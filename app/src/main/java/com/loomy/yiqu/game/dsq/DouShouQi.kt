package com.loomy.yiqu.game.dsq

/**
 * 斗兽棋（动物棋）规则引擎。
 * 棋盘 7 列 × 9 行，index = row * 7 + col；row 0 为上方（电脑·蓝方），row 8 为下方（玩家·红方）。
 * 兽穴：蓝方 (0,3)、红方 (8,3)；陷阱：蓝方 (0,2)(0,4)(1,3)、红方 (8,2)(8,4)(7,3)；
 * 河流：行 3~5 的 1、2 列 与 4、5 列。
 */
object DsqRules {
    const val RAT = 1
    const val CAT = 2
    const val DOG = 3
    const val WOLF = 4
    const val LEOPARD = 5
    const val TIGER = 6
    const val LION = 7
    const val ELEPHANT = 8

    val NAMES = arrayOf("", "鼠", "猫", "狗", "狼", "豹", "虎", "狮", "象")

    fun makePiece(side: Int, rank: Int): Int = side * 8 + rank
    fun sideOf(code: Int): Int = if (code > 8) 1 else 0
    fun rankOf(code: Int): Int = if (code > 8) code - 8 else code

    fun idx(r: Int, c: Int): Int = r * 7 + c

    val WATER = BooleanArray(63).also {
        for (r in 3..5) {
            it[idx(r, 1)] = true; it[idx(r, 2)] = true; it[idx(r, 4)] = true; it[idx(r, 5)] = true
        }
    }
    val TRAP_TOP = BooleanArray(63).also { it[idx(0, 2)] = true; it[idx(0, 4)] = true; it[idx(1, 3)] = true }
    val TRAP_BOTTOM = BooleanArray(63).also { it[idx(8, 2)] = true; it[idx(8, 4)] = true; it[idx(7, 3)] = true }
    const val DEN_TOP = 0 * 7 + 3
    const val DEN_BOTTOM = 8 * 7 + 3

    fun isTrapOf(side: Int, sq: Int): Boolean = if (side == 0) TRAP_BOTTOM[sq] else TRAP_TOP[sq]
    fun isDenOf(side: Int, sq: Int): Boolean = if (side == 0) sq == DEN_BOTTOM else sq == DEN_TOP
    fun isEnemyDen(side: Int, sq: Int): Boolean = if (side == 0) sq == DEN_TOP else sq == DEN_BOTTOM

    fun initialBoard(): IntArray {
        val b = IntArray(63)
        // 蓝方（上）
        b[idx(0, 0)] = makePiece(1, LION); b[idx(0, 6)] = makePiece(1, TIGER)
        b[idx(1, 1)] = makePiece(1, DOG); b[idx(1, 5)] = makePiece(1, CAT)
        b[idx(2, 0)] = makePiece(1, RAT); b[idx(2, 2)] = makePiece(1, LEOPARD)
        b[idx(2, 4)] = makePiece(1, WOLF); b[idx(2, 6)] = makePiece(1, ELEPHANT)
        // 红方（下）
        b[idx(6, 0)] = makePiece(0, ELEPHANT); b[idx(6, 2)] = makePiece(0, WOLF)
        b[idx(6, 4)] = makePiece(0, LEOPARD); b[idx(6, 6)] = makePiece(0, RAT)
        b[idx(7, 1)] = makePiece(0, CAT); b[idx(7, 5)] = makePiece(0, DOG)
        b[idx(8, 0)] = makePiece(0, TIGER); b[idx(8, 6)] = makePiece(0, LION)
        return b
    }

    /** 攻击方能否吃掉防守方（考虑陷阱、河流、鼠象相克）。 */
    fun canCapture(attRank: Int, attInWater: Boolean, defRank: Int, defInWater: Boolean, defInAttackerTrap: Boolean): Boolean {
        if (defInAttackerTrap) return true
        if (attRank == RAT && defRank == ELEPHANT) return !attInWater
        if (attRank == ELEPHANT && defRank == RAT) return false
        if (defInWater) return attRank == RAT && defRank == RAT
        if (attInWater) return false
        return attRank >= defRank
    }

    /**
     * 生成 side 的全部合法着法，编码 (from shl 6) or to；同时把「进入对方兽穴」的着法记入 flags 数组
     * （flags[i] 与 out[i] 对应）。
     */
    fun genMoves(board: IntArray, side: Int, out: IntArray, flags: BooleanArray? = null): Int {
        var n = 0
        val oppDen = if (side == 0) DEN_TOP else DEN_BOTTOM
        for (from in 0..62) {
            val code = board[from]
            if (code == 0 || sideOf(code) != side) continue
            val rank = rankOf(code)
            val r = from / 7
            val c = from % 7
            val attInWater = WATER[from]
            // 四方向走一步
            for (d in 0 until 4) {
                val nr = r + DR[d]
                val nc = c + DC[d]
                if (nr !in 0..8 || nc !in 0..6) continue
                val to = nr * 7 + nc
                if (isDenOf(side, to)) continue // 不能进入自己的兽穴
                if (WATER[to] && rank != RAT) continue // 只有鼠能下水
                val t = board[to]
                if (t != 0) {
                    if (sideOf(t) == side) continue
                    if (!canCapture(rank, attInWater, rankOf(t), WATER[to], isTrapOf(side, to))) continue
                }
                out[n] = (from shl 6) or to
                flags?.set(n, to == oppDen)
                n++
            }
            // 狮、虎跳河
            if (rank == LION || rank == TIGER) {
                for (d in 0 until 4) {
                    var nr = r + DR[d]
                    var nc = c + DC[d]
                    if (nr !in 0..8 || nc !in 0..6) continue
                    if (!WATER[nr * 7 + nc]) continue
                    var blocked = false
                    while (nr in 0..8 && nc in 0..6 && WATER[nr * 7 + nc]) {
                        if (board[nr * 7 + nc] == makePiece(0, RAT) || board[nr * 7 + nc] == makePiece(1, RAT)) blocked = true
                        nr += DR[d]
                        nc += DC[d]
                    }
                    if (blocked) continue
                    if (nr !in 0..8 || nc !in 0..6) continue
                    val to = nr * 7 + nc
                    if (isDenOf(side, to)) continue
                    val t = board[to]
                    if (t != 0) {
                        if (sideOf(t) == side) continue
                        if (!canCapture(rank, false, rankOf(t), false, isTrapOf(side, to))) continue
                    }
                    val mv = (from shl 6) or to
                    // 去重（例如与普通一步重复的情况不存在：跳河至少跨一格水）
                    var dup = false
                    for (k in 0 until n) if (out[k] == mv) { dup = true; break }
                    if (dup) continue
                    out[n] = mv
                    flags?.set(n, to == oppDen)
                    n++
                }
            }
        }
        return n
    }

    private val DR = intArrayOf(-1, 1, 0, 0)
    private val DC = intArrayOf(0, 0, -1, 1)

    /** 走一步（不做合法性检查），返回被吃棋子（0 表示无）。 */
    fun makeMove(board: IntArray, mv: Int): Int {
        val from = mv ushr 6
        val to = mv and 63
        val captured = board[to]
        board[to] = board[from]
        board[from] = 0
        return captured
    }

    fun unmakeMove(board: IntArray, mv: Int, captured: Int) {
        val from = mv ushr 6
        val to = mv and 63
        board[from] = board[to]
        board[to] = captured
    }

    fun findPiece(board: IntArray, side: Int, rank: Int): Int {
        val target = makePiece(side, rank)
        for (i in 0..62) if (board[i] == target) return i
        return -1
    }
}

/** 斗兽棋对局状态。 */
class DsqPosition(empty: Boolean = false) {
    val board = if (empty) IntArray(63) else DsqRules.initialBoard()
    var side = 0        // 0 = 红方（玩家，下方），1 = 蓝方（电脑，上方）
    var winner = -1     // -1 进行中，0/1 获胜方，2 和棋
    var winReason = ""
    var moveNumber = 0

    fun clone(): DsqPosition {
        val p = DsqPosition(true)
        board.copyInto(p.board)
        p.side = side
        p.winner = winner
        p.winReason = winReason
        p.moveNumber = moveNumber
        return p
    }

    fun key(): Long {
        var h = 1125899906842597L + side
        for (i in 0..62) h = h * 31 + board[i]
        return h
    }

    /**
     * 执行一步棋并更新胜负：进入对方兽穴直接获胜；对方棋子被吃光或对方无子可动也获胜。
     * 返回被吃棋子。调用方需保证 mv 合法。
     */
    fun applyMove(mv: Int): Int {
        val mover = side
        val to = mv and 63
        val flags = BooleanArray(1)
        val captured = DsqRules.makeMove(board, mv)
        moveNumber++
        side = 1 - mover
        if (DsqRules.isEnemyDen(mover, to)) {
            winner = mover
            winReason = "进入对方兽穴"
            return captured
        }
        // 对方是否还有棋子 / 是否可动
        var oppPieces = 0
        for (i in 0..62) if (board[i] != 0 && DsqRules.sideOf(board[i]) == side) oppPieces++
        if (oppPieces == 0) {
            winner = mover
            winReason = "吃光对方棋子"
            return captured
        }
        val out = IntArray(64)
        if (DsqRules.genMoves(board, side, out) == 0) {
            winner = mover
            winReason = "对方无子可动"
            return captured
        }
        return captured
    }
}