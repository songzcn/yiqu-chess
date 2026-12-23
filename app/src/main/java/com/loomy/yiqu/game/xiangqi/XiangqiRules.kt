package com.loomy.yiqu.game.xiangqi

/**
 * 中国象棋规则引擎。
 * 棋盘 90 格，index = row * 9 + col：row 0 为黑方底线（屏幕上方），row 9 为红方底线（屏幕下方）。
 * 红方（RED = 0）在下方，向上走；黑方（BLACK = 1）在上方，向下走。
 */
object XiangqiRules {
    const val RED = 0
    const val BLACK = 1

    const val KING = 0
    const val ADVISOR = 1
    const val ELEPHANT = 2
    const val HORSE = 3
    const val ROOK = 4
    const val CANNON = 5
    const val PAWN = 6

    /** 走法编码：from 在高位，to 在低 7 位（0..89 足够）。 */
    fun encode(from: Int, to: Int): Int = (from shl 7) or to
    fun fromOf(move: Int): Int = move ushr 7
    fun toOf(move: Int): Int = move and 127

    /** 棋子编码：0 表示空；否则 side * 8 + kind + 1。红方 1..7，黑方 9..15。 */
    fun makePiece(side: Int, kind: Int): Int = side * 8 + kind + 1
    fun sideOf(code: Int): Int = (code - 1) shr 3
    fun kindOf(code: Int): Int = (code - 1) and 7

    fun initialBoard(): IntArray {
        val b = IntArray(90)
        val back = intArrayOf(ROOK, HORSE, ELEPHANT, ADVISOR, KING, ADVISOR, ELEPHANT, HORSE, ROOK)
        for (c in 0 until 9) {
            b[c] = makePiece(BLACK, back[c])
            b[81 + c] = makePiece(RED, back[c])
        }
        b[2 * 9 + 1] = makePiece(BLACK, CANNON)
        b[2 * 9 + 7] = makePiece(BLACK, CANNON)
        b[7 * 9 + 1] = makePiece(RED, CANNON)
        b[7 * 9 + 7] = makePiece(RED, CANNON)
        for (c in intArrayOf(0, 2, 4, 6, 8)) {
            b[3 * 9 + c] = makePiece(BLACK, PAWN)
            b[6 * 9 + c] = makePiece(RED, PAWN)
        }
        return b
    }

    private fun inBoard(r: Int, c: Int): Boolean = r in 0..9 && c in 0..8

    private fun inPalace(side: Int, r: Int, c: Int): Boolean {
        if (c !in 3..5) return false
        return if (side == RED) r in 7..9 else r in 0..2
    }

    private fun onOwnSide(side: Int, r: Int): Boolean = if (side == RED) r >= 5 else r <= 4

    private val DR4 = intArrayOf(-1, 1, 0, 0)
    private val DC4 = intArrayOf(0, 0, -1, 1)

    /** 生成伪合法走法（不检查是否自将），返回数量；out 至少需要 256 个位置。 */
    fun genPseudo(board: IntArray, side: Int, out: IntArray): Int {
        var n = 0
        for (from in 0 until 90) {
            val code = board[from]
            if (code == 0 || sideOf(code) != side) continue
            val r = from / 9
            val c = from % 9
            when (kindOf(code)) {
                KING -> {
                    for (d in 0 until 4) {
                        val nr = r + DR4[d]; val nc = c + DC4[d]
                        if (!inPalace(side, nr, nc)) continue
                        val t = nr * 9 + nc
                        if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                    }
                    // 白脸将（飞将）：同列上第一个棋子若是对方将/帅，可以直接“吃”掉
                    val step = if (side == RED) -1 else 1
                    var rr = r + step
                    while (rr in 0..9) {
                        val t = rr * 9 + c
                        val p = board[t]
                        if (p != 0) {
                            if (sideOf(p) != side && kindOf(p) == KING) out[n++] = encode(from, t)
                            break
                        }
                        rr += step
                    }
                }
                ADVISOR -> {
                    for (dr in -1..1 step 2) for (dc in -1..1 step 2) {
                        val nr = r + dr; val nc = c + dc
                        if (!inPalace(side, nr, nc)) continue
                        val t = nr * 9 + nc
                        if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                    }
                }
                ELEPHANT -> {
                    for (dr in -2..2 step 4) for (dc in -2..2 step 4) {
                        val nr = r + dr; val nc = c + dc
                        if (!inBoard(nr, nc) || !onOwnSide(side, nr)) continue
                        if (board[(r + dr / 2) * 9 + (c + dc / 2)] != 0) continue // 塞象眼
                        val t = nr * 9 + nc
                        if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                    }
                }
                HORSE -> {
                    // (±2,±1) 与 (±1,±2)，马腿在长边方向紧邻一格
                    for (dr in -2..2 step 4) for (dc in -1..1 step 2) {
                        val nr = r + dr; val nc = c + dc
                        if (!inBoard(nr, nc)) continue
                        if (board[(r + dr / 2) * 9 + c] != 0) continue // 蹩马腿
                        val t = nr * 9 + nc
                        if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                    }
                    for (dr in -1..1 step 2) for (dc in -2..2 step 4) {
                        val nr = r + dr; val nc = c + dc
                        if (!inBoard(nr, nc)) continue
                        if (board[r * 9 + (c + dc / 2)] != 0) continue
                        val t = nr * 9 + nc
                        if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                    }
                }
                ROOK -> {
                    for (d in 0 until 4) {
                        var nr = r + DR4[d]; var nc = c + DC4[d]
                        while (inBoard(nr, nc)) {
                            val t = nr * 9 + nc
                            val p = board[t]
                            if (p == 0) {
                                out[n++] = encode(from, t)
                            } else {
                                if (sideOf(p) != side) out[n++] = encode(from, t)
                                break
                            }
                            nr += DR4[d]; nc += DC4[d]
                        }
                    }
                }
                CANNON -> {
                    for (d in 0 until 4) {
                        var nr = r + DR4[d]; var nc = c + DC4[d]
                        // 第一阶段：无炮架，只能走空位
                        while (inBoard(nr, nc)) {
                            val t = nr * 9 + nc
                            if (board[t] != 0) break
                            out[n++] = encode(from, t)
                            nr += DR4[d]; nc += DC4[d]
                        }
                        // 第二阶段：越过炮架，找到第一个棋子，若是敌子可以吃
                        if (!inBoard(nr, nc)) continue
                        nr += DR4[d]; nc += DC4[d]
                        while (inBoard(nr, nc)) {
                            val t = nr * 9 + nc
                            val p = board[t]
                            if (p != 0) {
                                if (sideOf(p) != side) out[n++] = encode(from, t)
                                break
                            }
                            nr += DR4[d]; nc += DC4[d]
                        }
                    }
                }
                PAWN -> {
                    val fwd = if (side == RED) -1 else 1
                    val crossed = if (side == RED) r <= 4 else r >= 5
                    var nr = r + fwd
                    if (nr in 0..9) {
                        val t = nr * 9 + c
                        if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                    }
                    if (crossed) {
                        for (dc in intArrayOf(-1, 1)) {
                            val nc = c + dc
                            if (nc !in 0..8) continue
                            val t = r * 9 + nc
                            if (board[t] == 0 || sideOf(board[t]) != side) out[n++] = encode(from, t)
                        }
                    }
                }
            }
        }
        return n
    }

    fun findKing(board: IntArray, side: Int): Int {
        val target = makePiece(side, KING)
        for (i in 0 until 90) {
            if (board[i] == target) return i
        }
        return -1
    }

    /** 将帅是否在同一条纵线上且中间无子（白脸将）。 */
    fun kingsFacing(board: IntArray): Boolean {
        var rk = -1
        var bk = -1
        for (i in 0 until 90) {
            val p = board[i]
            if (p == 0) continue
            if (kindOf(p) == KING) {
                if (sideOf(p) == RED) rk = i else bk = i
            }
        }
        if (rk < 0 || bk < 0) return false
        if (rk % 9 != bk % 9) return false
        val hi = minOf(rk, bk)
        val lo = maxOf(rk, bk)
        for (i in hi + 9 until lo step 9) if (board[i] != 0) return false
        return true
    }

    /** square 是否被 bySide 的棋子攻击（含将帅飞将、马腿、塞象眼等全部情况）。 */
    fun isAttacked(board: IntArray, square: Int, bySide: Int): Boolean {
        val r = square / 9
        val c = square % 9
        val pawn = makePiece(bySide, PAWN)
        if (bySide == RED) {
            if (r + 1 <= 9 && board[(r + 1) * 9 + c] == pawn) return true
            if (r <= 4) {
                if (c > 0 && board[r * 9 + c - 1] == pawn) return true
                if (c < 8 && board[r * 9 + c + 1] == pawn) return true
            }
        } else {
            if (r - 1 >= 0 && board[(r - 1) * 9 + c] == pawn) return true
            if (r >= 5) {
                if (c > 0 && board[r * 9 + c - 1] == pawn) return true
                if (c < 8 && board[r * 9 + c + 1] == pawn) return true
            }
        }
        // 马
        val horse = makePiece(bySide, HORSE)
        for (dr in -2..2 step 4) for (dc in -1..1 step 2) {
            val hr = r + dr; val hc = c + dc
            if (!inBoard(hr, hc)) continue
            if (board[hr * 9 + hc] != horse) continue
            val leg = (hr - dr / 2) * 9 + hc
            if (board[leg] == 0) return true
        }
        for (dr in -1..1 step 2) for (dc in -2..2 step 4) {
            val hr = r + dr; val hc = c + dc
            if (!inBoard(hr, hc)) continue
            if (board[hr * 9 + hc] != horse) continue
            val leg = hr * 9 + (hc - dc / 2)
            if (board[leg] == 0) return true
        }
        // 象
        val elephant = makePiece(bySide, ELEPHANT)
        if (onOwnSide(bySide, r)) {
            for (dr in -2..2 step 4) for (dc in -2..2 step 4) {
                val er = r + dr; val ec = c + dc
                if (!inBoard(er, ec) || !onOwnSide(bySide, er)) continue
                if (board[er * 9 + ec] != elephant) continue
                if (board[(r + dr / 2) * 9 + (c + dc / 2)] == 0) return true
            }
        }
        // 士
        val advisor = makePiece(bySide, ADVISOR)
        for (dr in -1..1 step 2) for (dc in -1..1 step 2) {
            val ar = r + dr; val ac = c + dc
            if (!inPalace(bySide, ar, ac)) continue
            if (board[ar * 9 + ac] == advisor) return true
        }
        // 车、炮、将（相邻或将帅对脸）
        val rook = makePiece(bySide, ROOK)
        val cannon = makePiece(bySide, CANNON)
        val king = makePiece(bySide, KING)
        for (d in 0 until 4) {
            var nr = r + DR4[d]; var nc = c + DC4[d]
            var dist = 0
            while (inBoard(nr, nc)) {
                dist++
                val p = board[nr * 9 + nc]
                if (p != 0) {
                    if (p == rook) return true
                    if (p == king) {
                        if (dist == 1 && inPalace(bySide, nr, nc)) return true
                        if (d < 2) return true // 同列飞将
                    }
                    break
                }
                nr += DR4[d]; nc += DC4[d]
            }
            // 炮：越过一个炮架后的第一个棋子若是对方炮
            if (inBoard(nr, nc)) {
                nr += DR4[d]; nc += DC4[d]
                while (inBoard(nr, nc)) {
                    val p = board[nr * 9 + nc]
                    if (p != 0) {
                        if (p == cannon) return true
                        break
                    }
                    nr += DR4[d]; nc += DC4[d]
                }
            }
        }
        return false
    }

    fun inCheck(board: IntArray, side: Int): Boolean {
        val k = findKing(board, side)
        if (k < 0) return true
        return isAttacked(board, k, 1 - side)
    }

    /** 落子并返回被吃的棋子（0 表示没有）。 */
    fun makeMove(board: IntArray, move: Int): Int {
        val from = fromOf(move)
        val to = toOf(move)
        val captured = board[to]
        board[to] = board[from]
        board[from] = 0
        return captured
    }

    fun unmakeMove(board: IntArray, move: Int, captured: Int) {
        val from = fromOf(move)
        val to = toOf(move)
        board[from] = board[to]
        board[to] = captured
    }

    /** 走完这一步后，行棋方自己的将帅是否安全。 */
    fun isLegal(board: IntArray, move: Int, side: Int): Boolean {
        val from = fromOf(move)
        val to = toOf(move)
        val moving = board[from]
        if (moving == 0 || sideOf(moving) != side) return false
        // 不能吃自己的子
        if (board[to] != 0 && sideOf(board[to]) == side) return false
        val king = findKing(board, side)
        if (king < 0) return false
        val captured = board[to]
        board[to] = moving
        board[from] = 0
        val ksq = if (from == king) to else king
        val bad = isAttacked(board, ksq, 1 - side)
        board[from] = moving
        board[to] = captured
        return !bad
    }

    /**
     * 生成全部合法走法，返回数量。out 与 scratch 均至少 256 个位置。
     * 内部只对自已的将（帅）做一次受攻击检测，飞将也包含在 isAttacked 里。
     */
    fun genLegal(board: IntArray, side: Int, out: IntArray, scratch: IntArray): Int {
        val n = genPseudo(board, side, scratch)
        val myKing = findKing(board, side)
        if (myKing < 0) return 0
        var m = 0
        for (i in 0 until n) {
            val mv = scratch[i]
            val from = fromOf(mv)
            val to = toOf(mv)
            val moving = board[from]
            val captured = board[to]
            board[to] = moving
            board[from] = 0
            val ksq = if (from == myKing) to else myKing
            val bad = isAttacked(board, ksq, 1 - side)
            board[from] = moving
            board[to] = captured
            if (!bad) out[m++] = mv
        }
        return m
    }

    fun genLegal(board: IntArray, side: Int, out: IntArray): Int = genLegal(board, side, out, IntArray(256))

    fun hasLegalMove(board: IntArray, side: Int): Boolean {
        val buf = IntArray(256)
        val n = genPseudo(board, side, buf)
        val myKing = findKing(board, side)
        if (myKing < 0) return false
        for (i in 0 until n) {
            val mv = buf[i]
            val from = fromOf(mv)
            val to = toOf(mv)
            val moving = board[from]
            val captured = board[to]
            board[to] = moving
            board[from] = 0
            val ksq = if (from == myKing) to else myKing
            val bad = isAttacked(board, ksq, 1 - side)
            board[from] = moving
            board[to] = captured
            if (!bad) return true
        }
        return false
    }

    /** 简易局面哈希，用于重复局面判和。 */
    fun positionKey(board: IntArray, side: Int): Long {
        var h = 1125899906842597L + side
        for (i in 0 until 90) {
            h = h * 31 + board[i]
        }
        return h
    }
}