package com.loomy.yiqu.game.shogi

/**
 * 日本将棋规则引擎。
 * 棋盘 9×9，index = row * 9 + col，row 0 为「一」段（上方，后手阵地），row 8 为「九」段（下方，先手·玩家阵地）。
 * 先手（side 0，玩家）在下方，向上走；后手（side 1，电脑）在上方，向下走。
 */
object ShogiRules {
    // 棋子种类
    const val P = 0      // 歩
    const val L = 1      // 香
    const val N = 2      // 桂
    const val S = 3      // 銀
    const val G = 4      // 金
    const val B = 5      // 角
    const val R = 6      // 飛
    const val K = 7      // 王・玉
    const val PP = 8     // と
    const val PL = 9     // 成香
    const val PN = 10    // 成桂
    const val PS = 11    // 成銀
    const val PB = 12    // 馬（龙马）
    const val PR = 13    // 龍（龙王）

    const val TYPE_COUNT = 14
    const val HAND_TYPES = 7 // P,L,N,S,G,B,R

    const val PROMOTE_FROM = 0
    const val PROMOTE_TO = 7
    var PROMOTE = intArrayOf(PP, PL, PN, PS, G, PB, PR, K)
    var UNPROMOTE = intArrayOf(P, L, N, S, G, B, R, K, P, L, N, S, B, R)

    val KANJI = arrayOf("歩", "香", "桂", "銀", "金", "角", "飛", "王", "と", "杏", "圭", "全", "馬", "龍")

    fun makePiece(side: Int, type: Int): Int = side * 16 + type + 1
    fun sideOf(code: Int): Int = (code - 1) shr 4
    fun typeOf(code: Int): Int = (code - 1) and 15

    fun isPromotable(t: Int): Boolean = t == P || t == L || t == N || t == S || t == B || t == R

    /** 持驹在手中的编号（P=0..R=6）。 */
    fun handIndexOf(type: Int): Int = when (type) {
        P -> 0; L -> 1; N -> 2; S -> 3; G -> 4; B -> 5; R -> 6
        PP -> 0; PL -> 1; PN -> 2; PS -> 3; PB -> 5; PR -> 6
        else -> -1
    }

    /** 走法编码：from（0..80 为棋盘格，81..87 为持驹打入）在 bits8+，to 在 bits1-7，bit0 = 升变。 */
    fun encode(from: Int, to: Int, promote: Boolean = false): Int = (from shl 8) or (to shl 1) or (if (promote) 1 else 0)
    fun fromOf(mv: Int): Int = mv ushr 8
    fun toOf(mv: Int): Int = (mv ushr 1) and 127
    fun isPromote(mv: Int): Boolean = (mv and 1) != 0
    fun isDrop(mv: Int): Boolean = fromOf(mv) >= 81

    fun initialBoard(): IntArray {
        val b = IntArray(81)
        val back = intArrayOf(L, N, S, G, K, G, S, N, L)
        for (c in 0..8) {
            b[c] = makePiece(1, back[c])
            b[72 + c] = makePiece(0, back[c])
            b[18 + c] = makePiece(1, P)
            b[54 + c] = makePiece(0, P)
        }
        b[1 * 9 + 1] = makePiece(1, R)
        b[1 * 9 + 7] = makePiece(1, B)
        b[7 * 9 + 7] = makePiece(0, R)
        b[7 * 9 + 1] = makePiece(0, B)
        return b
    }

    fun findKing(board: IntArray, side: Int): Int {
        val target = makePiece(side, K)
        for (i in 0..80) if (board[i] == target) return i
        return -1
    }

    private val DR4 = intArrayOf(-1, 1, 0, 0)
    private val DC4 = intArrayOf(0, 0, -1, 1)
    private val DRD = intArrayOf(-1, -1, 1, 1)
    private val DCD = intArrayOf(-1, 1, -1, 1)

    /** sq 是否被 by 方攻击。 */
    fun isAttacked(board: IntArray, sq: Int, by: Int): Boolean {
        val r = sq / 9
        val c = sq % 9
        val dir = if (by == 0) -1 else 1

        fun at(rr: Int, cc: Int): Int = if (rr in 0..8 && cc in 0..8) board[rr * 9 + cc] else 0

        fun isGoldLike(code: Int): Boolean =
            code == makePiece(by, G) || code == makePiece(by, PP) || code == makePiece(by, PL) ||
                code == makePiece(by, PN) || code == makePiece(by, PS)

        // 歩
        if (at(r - dir, c) == makePiece(by, P)) return true
        // 桂
        if (at(r - 2 * dir, c - 1) == makePiece(by, N) || at(r - 2 * dir, c + 1) == makePiece(by, N)) return true
        // 金・银（前进方向三格）
        for (dc in -1..1) {
            val p = at(r - dir, c + dc)
            if (isGoldLike(p) || p == makePiece(by, S)) return true
        }
        // 银（后退斜线）
        if (at(r + dir, c - 1) == makePiece(by, S) || at(r + dir, c + 1) == makePiece(by, S)) return true
        // 金（横向、后退）
        if (isGoldLike(at(r, c - 1)) || isGoldLike(at(r, c + 1)) || isGoldLike(at(r + dir, c))) return true
        // 王、龙马的斜向一步、龙王的横向一步
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val p = at(r + dr, c + dc)
            if (p == 0) continue
            if (p == makePiece(by, K)) return true
            val diag = dr != 0 && dc != 0
            if (diag && p == makePiece(by, PR)) return true
            if (!diag && p == makePiece(by, PB)) return true
        }
        // 飞车 / 龙王 / 香车（直线滑动）
        for (d in 0 until 4) {
            var rr = r + DR4[d]
            var cc = c + DC4[d]
            while (rr in 0..8 && cc in 0..8) {
                val p = board[rr * 9 + cc]
                if (p != 0) {
                    if (p == makePiece(by, R) || p == makePiece(by, PR)) return true
                    if (DC4[d] == 0 && p == makePiece(by, L) && DR4[d] == -dir) return true
                    break
                }
                rr += DR4[d]
                cc += DC4[d]
            }
        }
        // 角行 / 龙马（斜线滑动）
        for (d in 0 until 4) {
            var rr = r + DRD[d]
            var cc = c + DCD[d]
            while (rr in 0..8 && cc in 0..8) {
                val p = board[rr * 9 + cc]
                if (p != 0) {
                    if (p == makePiece(by, B) || p == makePiece(by, PB)) return true
                    break
                }
                rr += DRD[d]
                cc += DCD[d]
            }
        }
        return false
    }
}

/** 将棋局面。 */
class ShogiPosition(empty: Boolean = false) {
    val board = if (empty) IntArray(81) else ShogiRules.initialBoard()
    /** 持驹：hand[0] 为先手（玩家），hand[1] 为后手；下标 0..6 = 歩香桂銀金角飛。 */
    val hand = Array(2) { IntArray(ShogiRules.HAND_TYPES) }
    var side = 0
    var moveNumber = 1

    fun clone(): ShogiPosition {
        val p = ShogiPosition(true)
        board.copyInto(p.board)
        hand[0].copyInto(p.hand[0])
        hand[1].copyInto(p.hand[1])
        p.side = side
        p.moveNumber = moveNumber
        return p
    }

    fun inCheck(): Boolean {
        val k = ShogiRules.findKing(board, side)
        if (k < 0) return true
        return ShogiRules.isAttacked(board, k, 1 - side)
    }

    fun genPseudo(side: Int, out: IntArray): Int {
        var n = 0
        val dir = if (side == 0) -1 else 1
        for (from in 0..80) {
            val code = board[from]
            if (code == 0 || ShogiRules.sideOf(code) != side) continue
            val type = ShogiRules.typeOf(code)
            val r = from / 9
            val c = from % 9
            val inZoneFrom = if (side == 0) r <= 2 else r >= 6

            fun addMove(to: Int) {
                if (to !in 0..80) return
                val t = board[to]
                if (t != 0 && ShogiRules.sideOf(t) == side) return
                val tr = to / 9
                val inZone = inZoneFrom || (if (side == 0) tr <= 2 else tr >= 6)
                val promotable = ShogiRules.isPromotable(type)
                if (promotable && inZone) {
                    // 是否必须升变（歩/香到最底线，桂到最下两线）
                    val must = when (type) {
                        ShogiRules.P, ShogiRules.L -> (side == 0 && tr == 0) || (side == 1 && tr == 8)
                        ShogiRules.N -> (side == 0 && tr <= 1) || (side == 1 && tr >= 7)
                        else -> false
                    }
                    if (!must) out[n++] = ShogiRules.encode(from, to, false)
                    out[n++] = ShogiRules.encode(from, to, true)
                } else {
                    out[n++] = ShogiRules.encode(from, to, false)
                }
            }

            when (type) {
                ShogiRules.P -> addMove((r + dir) * 9 + c)
                ShogiRules.L -> {
                    var rr = r + dir
                    while (rr in 0..8) {
                        val to = rr * 9 + c
                        if (board[to] != 0) {
                            if (ShogiRules.sideOf(board[to]) != side) addMove(to)
                            break
                        }
                        addMove(to)
                        rr += dir
                    }
                }
                ShogiRules.N -> {
                    addMove((r + 2 * dir) * 9 + c - 1)
                    addMove((r + 2 * dir) * 9 + c + 1)
                }
                ShogiRules.S -> {
                    addMove((r + dir) * 9 + c - 1); addMove((r + dir) * 9 + c); addMove((r + dir) * 9 + c + 1)
                    addMove((r - dir) * 9 + c - 1); addMove((r - dir) * 9 + c + 1)
                }
                ShogiRules.G, ShogiRules.PP, ShogiRules.PL, ShogiRules.PN, ShogiRules.PS -> {
                    addMove((r + dir) * 9 + c - 1); addMove((r + dir) * 9 + c); addMove((r + dir) * 9 + c + 1)
                    addMove(r * 9 + c - 1); addMove(r * 9 + c + 1)
                    addMove((r - dir) * 9 + c)
                }
                ShogiRules.K -> {
                    for (dr in -1..1) for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        addMove((r + dr) * 9 + c + dc)
                    }
                }
                ShogiRules.B, ShogiRules.PB -> {
                    if (type == ShogiRules.PB) {
                        for (d in 0 until 4) addMove((r + intArrayOf(-1, 1, 0, 0)[d]) * 9 + c + intArrayOf(0, 0, -1, 1)[d])
                    }
                    for (d in 0 until 4) {
                        var rr = r + intArrayOf(-1, -1, 1, 1)[d]
                        var cc = c + intArrayOf(-1, 1, -1, 1)[d]
                        while (rr in 0..8 && cc in 0..8) {
                            val to = rr * 9 + cc
                            if (board[to] != 0) {
                                if (ShogiRules.sideOf(board[to]) != side) addMove(to)
                                break
                            }
                            addMove(to)
                            rr += intArrayOf(-1, -1, 1, 1)[d]
                            cc += intArrayOf(-1, 1, -1, 1)[d]
                        }
                    }
                }
                ShogiRules.R, ShogiRules.PR -> {
                    if (type == ShogiRules.PR) {
                        for (d in 0 until 4) addMove((r + intArrayOf(-1, -1, 1, 1)[d]) * 9 + c + intArrayOf(-1, 1, -1, 1)[d])
                    }
                    for (d in 0 until 4) {
                        var rr = r + intArrayOf(-1, 1, 0, 0)[d]
                        var cc = c + intArrayOf(0, 0, -1, 1)[d]
                        while (rr in 0..8 && cc in 0..8) {
                            val to = rr * 9 + cc
                            if (board[to] != 0) {
                                if (ShogiRules.sideOf(board[to]) != side) addMove(to)
                                break
                            }
                            addMove(to)
                            rr += intArrayOf(-1, 1, 0, 0)[d]
                            cc += intArrayOf(0, 0, -1, 1)[d]
                        }
                    }
                }
            }
        }
        // 持驹打入
        val h = hand[side]
        val lastRank = if (side == 0) 0 else 8
        for (hi in 0 until ShogiRules.HAND_TYPES) {
            if (h[hi] <= 0) continue
            for (to in 0..80) {
                if (board[to] != 0) continue
                val tr = to / 9
                val tc = to % 9
                var ok = true
                when (hi) {
                    0 -> { // 歩：二步禁 + 不可打在最底线
                        if (tr == lastRank) ok = false
                        else {
                            val ownPawn = ShogiRules.makePiece(side, ShogiRules.P)
                            for (rr in 0..8) if (board[rr * 9 + tc] == ownPawn) {
                                ok = false
                                break
                            }
                        }
                    }
                    1 -> if (tr == lastRank) ok = false // 香
                    2 -> if (side == 0 && tr <= 1 || side == 1 && tr >= 7) ok = false // 桂
                }
                if (ok) out[n++] = ShogiRules.encode(81 + hi, to)
            }
        }
        return n
    }

    /** 生成全部合法着法；out 与 scratch 至少 600 个位置。 */
    fun genLegal(out: IntArray, scratch: IntArray): Int {
        val mover = side
        val n = genPseudo(mover, scratch)
        val k0 = ShogiRules.findKing(board, mover)
        if (k0 < 0) return 0
        var m = 0
        for (i in 0 until n) {
            val mv = scratch[i]
            val undo = makeMove(mv)
            val ksq = if (!ShogiRules.isDrop(mv) && ShogiRules.fromOf(mv) == k0) ShogiRules.toOf(mv) else k0
            val bad = ShogiRules.isAttacked(board, ksq, 1 - mover)
            unmakeMove(mv, undo)
            if (!bad) out[m++] = mv
        }
        return m
    }

    fun hasLegalMove(): Boolean {
        val out = IntArray(600)
        val scratch = IntArray(600)
        return genLegal(out, scratch) > 0
    }

    /** 走一步，返回撤销信息（供 unmakeMove 使用）。 */
    fun makeMove(mv: Int): Int {
        val from = ShogiRules.fromOf(mv)
        val to = ShogiRules.toOf(mv)
        val mover = side
        if (from >= 81) {
            // 打入
            val hi = from - 81
            hand[mover][hi]--
            board[to] = ShogiRules.makePiece(mover, handTypeToPiece(hi))
            side = 1 - mover
            moveNumber++
            return (mover shl 12)
        }
        val p = board[from]
        val type = ShogiRules.typeOf(p)
        val captured = board[to]
        val undo = captured or (p shl 6) or (mover shl 12)
        if (captured != 0) {
            val capType = ShogiRules.typeOf(captured)
            hand[mover][ShogiRules.handIndexOf(capType)]++
        }
        board[from] = 0
        board[to] = if (ShogiRules.isPromote(mv)) ShogiRules.makePiece(mover, ShogiRules.PROMOTE[type]) else p
        side = 1 - mover
        moveNumber++
        return undo
    }

    fun unmakeMove(mv: Int, undo: Int) {
        val from = ShogiRules.fromOf(mv)
        val to = ShogiRules.toOf(mv)
        val mover = (undo ushr 12) and 1
        if (from >= 81) {
            board[to] = 0
            hand[mover][from - 81]++
            side = mover
            moveNumber--
            return
        }
        val captured = undo and 63
        val orig = (undo ushr 6) and 63
        board[from] = orig
        board[to] = captured
        if (captured != 0) hand[mover][ShogiRules.handIndexOf(ShogiRules.typeOf(captured))]--
        side = mover
        moveNumber--
    }

    private fun handTypeToPiece(hi: Int): Int = when (hi) {
        0 -> ShogiRules.P; 1 -> ShogiRules.L; 2 -> ShogiRules.N; 3 -> ShogiRules.S
        4 -> ShogiRules.G; 5 -> ShogiRules.B; else -> ShogiRules.R
    }

    fun positionKey(): Long {
        var h = 1125899906842597L + side
        for (i in 0..80) h = h * 31 + board[i]
        for (s in 0..1) for (i in 0 until ShogiRules.HAND_TYPES) h = h * 31 + hand[s][i]
        return h
    }
}

/** 将棋记谱（简式）：先手 ▲７六歩、▲５五金打，后手 △８四歩 等。 */
object ShogiNotation {
    private val RANK_KANJI = arrayOf("一", "二", "三", "四", "五", "六", "七", "八", "九")

    fun squareName(sq: Int): String {
        val r = sq / 9
        val c = sq % 9
        val file = 9 - c
        return "" + file + RANK_KANJI[r]
    }

    fun handIndexToType(hi: Int): Int = when (hi) {
        0 -> ShogiRules.P; 1 -> ShogiRules.L; 2 -> ShogiRules.N; 3 -> ShogiRules.S
        4 -> ShogiRules.G; 5 -> ShogiRules.B; else -> ShogiRules.R
    }

    fun toNotation(boardBefore: IntArray, mv: Int): String {
        val to = ShogiRules.toOf(mv)
        val sb = StringBuilder()
        sb.append(squareName(to))
        if (ShogiRules.isDrop(mv)) {
            val hi = ShogiRules.fromOf(mv) - 81
            sb.append(ShogiRules.KANJI[handIndexToType(hi)]).append("打")
        } else {
            val p = boardBefore[ShogiRules.fromOf(mv)]
            val type = ShogiRules.typeOf(p)
            sb.append(ShogiRules.KANJI[type])
            if (ShogiRules.isPromote(mv)) sb.append("成")
        }
        return sb.toString()
    }
}
