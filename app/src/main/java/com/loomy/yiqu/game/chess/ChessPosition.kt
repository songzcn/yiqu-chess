package com.loomy.yiqu.game.chess

/** 国际象棋局面：棋盘 + 易位权 + 吃过路兵 + 半回合计数，支持 make/unmake。 */
class ChessPosition(boardIn: IntArray = ChessRules.initialBoard()) {
    val board = boardIn.copyOf()
    var side = ChessRules.WHITE
    var castling = 15
    var ep = -1
    var halfmove = 0
    var fullmove = 1

    fun clone(): ChessPosition {
        val p = ChessPosition(board)
        p.side = side
        p.castling = castling
        p.ep = ep
        p.halfmove = halfmove
        p.fullmove = fullmove
        return p
    }

    fun inCheck(): Boolean = ChessRules.inCheck(board, side)

    /** 生成全部合法着法；out 与 scratch 至少 256 个位置。 */
    fun genLegal(out: IntArray, scratch: IntArray): Int {
        val mover = side
        val n = ChessRules.genPseudo(board, mover, castling, ep, scratch)
        val k0 = ChessRules.findKing(board, mover)
        var m = 0
        for (i in 0 until n) {
            val mv = scratch[i]
            val undo = makeMove(mv)
            val ksq = if (ChessRules.fromOf(mv) == k0) ChessRules.toOf(mv) else k0
            val bad = ChessRules.isAttacked(board, ksq, 1 - mover)
            unmakeMove(mv, undo)
            if (!bad) out[m++] = mv
        }
        return m
    }

    fun hasLegalMove(): Boolean {
        val out = IntArray(256)
        val scratch = IntArray(256)
        return genLegal(out, scratch) > 0
    }

    /** 走一步，返回撤销信息（供 unmakeMove 使用）。 */
    fun makeMove(mv: Int): Int {
        val from = ChessRules.fromOf(mv)
        val to = ChessRules.toOf(mv)
        val p = board[from]
        val s = ChessRules.sideOf(p)
        val kind = ChessRules.kindOf(p)
        val captured = board[to]
        val undo = captured or (castling shl 5) or ((ep + 1) shl 9) or (halfmove shl 16)

        // 更新易位权
        var rights = castling
        if (kind == ChessRules.KING) {
            rights = rights and if (s == ChessRules.WHITE) (ChessRules.CASTLE_BK or ChessRules.CASTLE_BQ) else (ChessRules.CASTLE_WK or ChessRules.CASTLE_WQ)
        }
        when (from) {
            56 -> rights = rights and ChessRules.CASTLE_WQ.inv()
            63 -> rights = rights and ChessRules.CASTLE_WK.inv()
            0 -> rights = rights and ChessRules.CASTLE_BQ.inv()
            7 -> rights = rights and ChessRules.CASTLE_BK.inv()
        }
        when (to) {
            56 -> rights = rights and ChessRules.CASTLE_WQ.inv()
            63 -> rights = rights and ChessRules.CASTLE_WK.inv()
            0 -> rights = rights and ChessRules.CASTLE_BQ.inv()
            7 -> rights = rights and ChessRules.CASTLE_BK.inv()
        }
        castling = rights

        // 半回合计数与过路兵
        if (kind == ChessRules.PAWN || captured != 0 || ChessRules.isEnPassant(mv)) halfmove = 0 else halfmove++
        ep = -1
        if (kind == ChessRules.PAWN && kotlin.math.abs(to - from) == 16) {
            ep = (from + to) / 2
        }

        // 落子
        val promo = ChessRules.promoOf(mv)
        board[to] = if (promo >= 0) ChessRules.makePiece(s, promo) else p
        board[from] = 0
        if (ChessRules.isEnPassant(mv)) {
            board[if (s == ChessRules.WHITE) to + 8 else to - 8] = 0
        }
        if (ChessRules.isCastle(mv)) {
            if (to > from) {
                board[from + 1] = board[from + 3]
                board[from + 3] = 0
            } else {
                board[from - 1] = board[from - 4]
                board[from - 4] = 0
            }
        }
        side = 1 - s
        if (s == ChessRules.BLACK) fullmove++
        return undo
    }

    fun unmakeMove(mv: Int, undo: Int) {
        val from = ChessRules.fromOf(mv)
        val to = ChessRules.toOf(mv)
        val moved = board[to]
        val s = ChessRules.sideOf(moved)
        board[from] = if (ChessRules.promoOf(mv) >= 0) ChessRules.makePiece(s, ChessRules.PAWN) else moved
        board[to] = undo and 31
        if (ChessRules.isEnPassant(mv)) {
            board[if (s == ChessRules.WHITE) to + 8 else to - 8] = ChessRules.makePiece(1 - s, ChessRules.PAWN)
        }
        if (ChessRules.isCastle(mv)) {
            if (to > from) {
                board[from + 3] = board[from + 1]
                board[from + 1] = 0
            } else {
                board[from - 4] = board[from - 1]
                board[from - 1] = 0
            }
        }
        castling = (undo ushr 5) and 15
        ep = ((undo ushr 9) and 127) - 1
        halfmove = (undo ushr 16) and 255
        side = s
        if (s == ChessRules.BLACK) fullmove--
    }

    fun squareName(sq: Int): String {
        val f = sq and 7
        val r = sq ushr 3
        return "" + ('a' + f) + ('8' - r)
    }

    /** 简易局面键（用于重复局面判和）。 */
    fun positionKey(): Long {
        var h = 1125899906842597L + side * 31 + castling * 7 + (ep + 1)
        for (i in 0..63) h = h * 31 + board[i]
        return h
    }
}

/** 代数记谱（简化 SAN）：如 e4、Nf3、exd5、e8=Q、O-O、Qxh7+。 */
object ChessNotation {
    private val LETTERS = arrayOf("K", "Q", "R", "B", "N", "")

    fun toSan(pos: ChessPosition, mv: Int): String {
        if (ChessRules.isCastle(mv)) {
            val base = if (ChessRules.toOf(mv) > ChessRules.fromOf(mv)) "O-O" else "O-O-O"
            return base + suffix(pos, mv)
        }
        val from = ChessRules.fromOf(mv)
        val to = ChessRules.toOf(mv)
        val p = pos.board[from]
        val kind = ChessRules.kindOf(p)
        val captured = pos.board[to] != 0 || ChessRules.isEnPassant(mv)
        val sb = StringBuilder()
        sb.append(LETTERS[kind])
        if (kind == ChessRules.PAWN && captured) sb.append('a' + (from and 7))
        if (captured) sb.append('x')
        sb.append(pos.squareName(to))
        val promo = ChessRules.promoOf(mv)
        if (promo >= 0) {
            sb.append('=').append(LETTERS[promo])
        }
        sb.append(suffix(pos, mv))
        return sb.toString()
    }

    private fun suffix(pos: ChessPosition, mv: Int): String {
        val undo = pos.makeMove(mv)
        val opp = pos.side
        val check = ChessRules.inCheck(pos.board, opp)
        val anyMove = pos.hasLegalMove()
        pos.unmakeMove(mv, undo)
        return if (!anyMove && check) "#" else if (!anyMove) "" else if (check) "+" else ""
    }
}