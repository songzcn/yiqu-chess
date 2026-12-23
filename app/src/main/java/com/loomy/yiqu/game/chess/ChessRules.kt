package com.loomy.yiqu.game.chess

/**
 * 国际象棋规则引擎。
 * 棋盘 64 格，index = row * 8 + col，row 0 为黑方底线（上方），row 7 为白方底线（下方）。
 * 白方（WHITE = 0，玩家）向上走，黑方（BLACK = 1）向下走。
 */
object ChessRules {
    const val WHITE = 0
    const val BLACK = 1

    const val KING = 0
    const val QUEEN = 1
    const val ROOK = 2
    const val BISHOP = 3
    const val KNIGHT = 4
    const val PAWN = 5

    /** 易位权位掩码 */
    const val CASTLE_WK = 1
    const val CASTLE_WQ = 2
    const val CASTLE_BK = 4
    const val CASTLE_BQ = 8

    fun makePiece(side: Int, kind: Int): Int = side * 8 + kind + 1
    fun sideOf(code: Int): Int = (code - 1) shr 3
    fun kindOf(code: Int): Int = (code - 1) and 7

    /**
     * 走法编码：bits0-5 = to，bits6-11 = from，bits12-14 = 升变类型+1（0 表示不升变），
     * bit15 = 易位，bit16 = 吃过路兵。
     */
    fun encode(from: Int, to: Int, promo: Int = -1, castle: Boolean = false, enPassant: Boolean = false): Int {
        var m = to or (from shl 6)
        if (promo >= 0) m = m or ((promo + 1) shl 12)
        if (castle) m = m or (1 shl 15)
        if (enPassant) m = m or (1 shl 16)
        return m
    }

    fun toOf(m: Int): Int = m and 63
    fun fromOf(m: Int): Int = (m ushr 6) and 63
    fun promoOf(m: Int): Int = ((m ushr 12) and 7) - 1
    fun isCastle(m: Int): Boolean = (m and (1 shl 15)) != 0
    fun isEnPassant(m: Int): Boolean = (m and (1 shl 16)) != 0

    val PROMO_TYPES = intArrayOf(QUEEN, ROOK, BISHOP, KNIGHT)

    fun initialBoard(): IntArray {
        val b = IntArray(64)
        val back = intArrayOf(ROOK, KNIGHT, BISHOP, QUEEN, KING, BISHOP, KNIGHT, ROOK)
        for (c in 0..7) {
            b[c] = makePiece(BLACK, back[c])
            b[56 + c] = makePiece(WHITE, back[c])
            b[8 + c] = makePiece(BLACK, PAWN)
            b[48 + c] = makePiece(WHITE, PAWN)
        }
        return b
    }

    private val KNIGHT_D = arrayOf(
        intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
        intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1),
    )
    private val KING_D = arrayOf(
        intArrayOf(-1, -1), intArrayOf(-1, 0), intArrayOf(-1, 1), intArrayOf(0, -1),
        intArrayOf(0, 1), intArrayOf(1, -1), intArrayOf(1, 0), intArrayOf(1, 1),
    )
    private val ROOK_DIRS = arrayOf(intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1))
    private val BISHOP_DIRS = arrayOf(intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1))

    fun findKing(board: IntArray, side: Int): Int {
        val target = makePiece(side, KING)
        for (i in 0..63) if (board[i] == target) return i
        return -1
    }

    /** square 是否被 bySide 攻击。 */
    fun isAttacked(board: IntArray, square: Int, bySide: Int): Boolean {
        val r = square ushr 3
        val c = square and 7
        // 兵
        val pawn = makePiece(bySide, PAWN)
        val pr = if (bySide == WHITE) r + 1 else r - 1
        if (pr in 0..7) {
            if (c > 0 && board[pr * 8 + c - 1] == pawn) return true
            if (c < 7 && board[pr * 8 + c + 1] == pawn) return true
        }
        // 马
        val knight = makePiece(bySide, KNIGHT)
        for (d in KNIGHT_D) {
            val nr = r + d[0]
            val nc = c + d[1]
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == knight) return true
        }
        // 王
        val king = makePiece(bySide, KING)
        for (d in KING_D) {
            val nr = r + d[0]
            val nc = c + d[1]
            if (nr in 0..7 && nc in 0..7 && board[nr * 8 + nc] == king) return true
        }
        // 车 / 后（直线）
        val rook = makePiece(bySide, ROOK)
        val queen = makePiece(bySide, QUEEN)
        for (d in ROOK_DIRS) {
            var nr = r + d[0]
            var nc = c + d[1]
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr * 8 + nc]
                if (p != 0) {
                    if (p == rook || p == queen) return true
                    break
                }
                nr += d[0]
                nc += d[1]
            }
        }
        // 象 / 后（斜线）
        val bishop = makePiece(bySide, BISHOP)
        for (d in BISHOP_DIRS) {
            var nr = r + d[0]
            var nc = c + d[1]
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr * 8 + nc]
                if (p != 0) {
                    if (p == bishop || p == queen) return true
                    break
                }
                nr += d[0]
                nc += d[1]
            }
        }
        return false
    }

    fun inCheck(board: IntArray, side: Int): Boolean {
        val k = findKing(board, side)
        if (k < 0) return true
        return isAttacked(board, k, 1 - side)
    }

    /** 生成伪合法走法（王可能处于被将军状态，需再过滤）。 */
    fun genPseudo(board: IntArray, side: Int, castling: Int, ep: Int, out: IntArray): Int {
        var n = 0
        for (from in 0..63) {
            val code = board[from]
            if (code == 0 || sideOf(code) != side) continue
            val r = from ushr 3
            val c = from and 7
            when (kindOf(code)) {
                PAWN -> {
                    val dir = if (side == WHITE) -1 else 1
                    val startRow = if (side == WHITE) 6 else 1
                    val lastRow = if (side == WHITE) 0 else 7
                    val nr = r + dir
                    if (nr in 0..7) {
                        val fwd = nr * 8 + c
                        if (board[fwd] == 0) {
                            if (nr == lastRow) {
                                for (p in PROMO_TYPES) out[n++] = encode(from, fwd, p)
                            } else {
                                out[n++] = encode(from, fwd)
                                if (r == startRow) {
                                    val fwd2 = (r + 2 * dir) * 8 + c
                                    if (board[fwd2] == 0) out[n++] = encode(from, fwd2)
                                }
                            }
                        }
                        for (dc in intArrayOf(-1, 1)) {
                            val nc = c + dc
                            if (nc !in 0..7) continue
                            val to = nr * 8 + nc
                            val t = board[to]
                            if (t != 0 && sideOf(t) != side) {
                                if (nr == lastRow) {
                                    for (p in PROMO_TYPES) out[n++] = encode(from, to, p)
                                } else {
                                    out[n++] = encode(from, to)
                                }
                            } else if (t == 0 && to == ep) {
                                out[n++] = encode(from, to, -1, false, true)
                            }
                        }
                    }
                }
                KNIGHT -> {
                    for (d in KNIGHT_D) {
                        val nr = r + d[0]
                        val nc = c + d[1]
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val to = nr * 8 + nc
                        val t = board[to]
                        if (t == 0 || sideOf(t) != side) out[n++] = encode(from, to)
                    }
                }
                KING -> {
                    for (d in KING_D) {
                        val nr = r + d[0]
                        val nc = c + d[1]
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val to = nr * 8 + nc
                        val t = board[to]
                        if (t == 0 || sideOf(t) != side) out[n++] = encode(from, to)
                    }
                    // 易位
                    if (side == WHITE && from == 60) {
                        if ((castling and CASTLE_WK) != 0 && board[61] == 0 && board[62] == 0 &&
                            board[63] == makePiece(WHITE, ROOK)
                        ) {
                            if (!isAttacked(board, 60, BLACK) && !isAttacked(board, 61, BLACK) && !isAttacked(board, 62, BLACK)) {
                                out[n++] = encode(60, 62, -1, true)
                            }
                        }
                        if ((castling and CASTLE_WQ) != 0 && board[59] == 0 && board[58] == 0 && board[57] == 0 &&
                            board[56] == makePiece(WHITE, ROOK)
                        ) {
                            if (!isAttacked(board, 60, BLACK) && !isAttacked(board, 59, BLACK) && !isAttacked(board, 58, BLACK)) {
                                out[n++] = encode(60, 58, -1, true)
                            }
                        }
                    } else if (side == BLACK && from == 4) {
                        if ((castling and CASTLE_BK) != 0 && board[5] == 0 && board[6] == 0 &&
                            board[7] == makePiece(BLACK, ROOK)
                        ) {
                            if (!isAttacked(board, 4, WHITE) && !isAttacked(board, 5, WHITE) && !isAttacked(board, 6, WHITE)) {
                                out[n++] = encode(4, 6, -1, true)
                            }
                        }
                        if ((castling and CASTLE_BQ) != 0 && board[3] == 0 && board[2] == 0 && board[1] == 0 &&
                            board[0] == makePiece(BLACK, ROOK)
                        ) {
                            if (!isAttacked(board, 4, WHITE) && !isAttacked(board, 3, WHITE) && !isAttacked(board, 2, WHITE)) {
                                out[n++] = encode(4, 2, -1, true)
                            }
                        }
                    }
                }
                ROOK, BISHOP, QUEEN -> {
                    val dirs = when (kindOf(code)) {
                        ROOK -> ROOK_DIRS
                        BISHOP -> BISHOP_DIRS
                        else -> ALL_DIRS
                    }
                    for (d in dirs) {
                        var nr = r + d[0]
                        var nc = c + d[1]
                        while (nr in 0..7 && nc in 0..7) {
                            val to = nr * 8 + nc
                            val t = board[to]
                            if (t == 0) {
                                out[n++] = encode(from, to)
                            } else {
                                if (sideOf(t) != side) out[n++] = encode(from, to)
                                break
                            }
                            nr += d[0]
                            nc += d[1]
                        }
                    }
                }
            }
        }
        return n
    }

    private val ALL_DIRS = arrayOf(
        intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1),
        intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1),
    )

    /** 落子（不检查合法性），返回被吃棋子（0 表示无）。用于简单遍历与测试。
     * 若提供 state 信息（castling/ep）请使用 ChessPosition。 */
    fun makeMove(board: IntArray, move: Int): Int {
        val from = fromOf(move)
        val to = toOf(move)
        val p = board[from]
        val captured = board[to]
        board[to] = if (promoOf(move) >= 0) makePiece(sideOf(p), promoOf(move)) else p
        board[from] = 0
        if (isEnPassant(move)) {
            val capSq = if (sideOf(p) == WHITE) to + 8 else to - 8
            board[capSq] = 0
        }
        if (isCastle(move)) {
            if (to > from) {
                val rook = board[from + 3]
                board[from + 3] = 0
                board[from + 1] = rook
            } else {
                val rook = board[from - 4]
                board[from - 4] = 0
                board[from - 1] = rook
            }
        }
        return captured
    }

    fun unmakeMove(board: IntArray, move: Int, captured: Int) {
        val from = fromOf(move)
        val to = toOf(move)
        val moved = board[to]
        val side = sideOf(moved)
        board[from] = if (promoOf(move) >= 0) makePiece(side, PAWN) else moved
        board[to] = captured
        if (isEnPassant(move)) {
            val capSq = if (side == WHITE) to + 8 else to - 8
            board[capSq] = makePiece(1 - side, PAWN)
        }
        if (isCastle(move)) {
            if (to > from) {
                val rook = board[from + 1]
                board[from + 1] = 0
                board[from + 3] = rook
            } else {
                val rook = board[from - 1]
                board[from - 1] = 0
                board[from - 4] = rook
            }
        }
    }
}