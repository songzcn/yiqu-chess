package com.loomy.yiqu

import com.loomy.yiqu.game.chess.ChessAI
import com.loomy.yiqu.game.chess.ChessNotation
import com.loomy.yiqu.game.chess.ChessPosition
import com.loomy.yiqu.game.chess.ChessRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

    private fun perft(p: ChessPosition, depth: Int): Long {
        if (depth == 0) return 1
        val out = IntArray(256)
        val scratch = IntArray(256)
        val n = p.genLegal(out, scratch)
        if (depth == 1) return n.toLong()
        var total = 0L
        for (i in 0 until n) {
            val mv = out[i]
            val undo = p.makeMove(mv)
            total += perft(p, depth - 1)
            p.unmakeMove(mv, undo)
        }
        return total
    }

    private fun parseFen(fen: String): ChessPosition {
        val parts = fen.trim().split(Regex("\\s+"))
        val pos = ChessPosition(IntArray(64))
        var r = 0
        var c = 0
        for (ch in parts[0]) {
            when {
                ch == '/' -> { r++; c = 0 }
                ch.isDigit() -> c += ch - '0'
                else -> {
                    val side = if (ch.isUpperCase()) ChessRules.WHITE else ChessRules.BLACK
                    val kind = when (ch.uppercaseChar()) {
                        'K' -> ChessRules.KING
                        'Q' -> ChessRules.QUEEN
                        'R' -> ChessRules.ROOK
                        'B' -> ChessRules.BISHOP
                        'N' -> ChessRules.KNIGHT
                        else -> ChessRules.PAWN
                    }
                    pos.board[r * 8 + c] = ChessRules.makePiece(side, kind)
                    c++
                }
            }
        }
        pos.side = if (parts[1] == "w") ChessRules.WHITE else ChessRules.BLACK
        var rights = 0
        if (parts.size > 2) {
            if ('K' in parts[2]) rights = rights or ChessRules.CASTLE_WK
            if ('Q' in parts[2]) rights = rights or ChessRules.CASTLE_WQ
            if ('k' in parts[2]) rights = rights or ChessRules.CASTLE_BK
            if ('q' in parts[2]) rights = rights or ChessRules.CASTLE_BQ
        }
        pos.castling = rights
        pos.ep = if (parts.size > 3 && parts[3] != "-") {
            val f = parts[3][0] - 'a'
            val rk = '8' - parts[3][1]
            rk * 8 + f
        } else -1
        return pos
    }

    @Test
    fun perftInitial() {
        val p = ChessPosition()
        assertEquals(20L, perft(p, 1))
        assertEquals(400L, perft(p, 2))
        assertEquals(8902L, perft(p, 3))
        assertEquals(197281L, perft(p, 4))
    }

    @Test
    fun perftKiwipete() {
        // 含易位、吃过路兵、升变等各种情况的经典测试局面
        val fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        val p = parseFen(fen)
        assertEquals(48L, perft(p, 1))
        assertEquals(2039L, perft(p, 2))
        assertEquals(97862L, perft(p, 3))
    }

    @Test
    fun sanNotation() {
        val p = ChessPosition()
        // 白 e2-e4: e2 = row6 col4 = 52, e4 = row4 col4 = 36
        assertEquals("e4", ChessNotation.toSan(p, ChessRules.encode(52, 36)))
        // 白 Nf3: g1 = 62 → f3 = row5 col5 = 45
        assertEquals("Nf3", ChessNotation.toSan(p, ChessRules.encode(62, 45)))
        // 黑 e7-e5: e7 = row1 col4 = 12, e5 = row3 col4 = 28
        assertEquals("e5", ChessNotation.toSan(p, ChessRules.encode(12, 28)))
        // 白 Qh5: d1 = 59 → h5 = row3 col7 = 31
        assertEquals("Qh5", ChessNotation.toSan(p, ChessRules.encode(59, 31)))
    }

    @Test
    fun castlingAndEnPassantMoves() {
        // 易位局面：白王 e1、白车 h1/a1，且 f1/g1 未被攻击
        val fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val p = parseFen(fen)
        val out = IntArray(256)
        val n = p.genLegal(out, IntArray(256))
        val moves = (0 until n).map { out[it] }
        assertTrue(moves.any { ChessRules.isCastle(it) && ChessRules.toOf(it) == 62 })  // O-O
        assertTrue(moves.any { ChessRules.isCastle(it) && ChessRules.toOf(it) == 58 })  // O-O-O
        // 执行易位后车也移动
        val castle = moves.first { ChessRules.isCastle(it) && ChessRules.toOf(it) == 62 }
        p.makeMove(castle)
        assertEquals(ChessRules.makePiece(ChessRules.WHITE, ChessRules.ROOK), p.board[61])
        assertEquals(0, p.board[63])

        // 吃过路兵：白兵 e5（row3 col4），黑兵刚走 d7-d5（row3 col3），ep = d6（row2 col3）
        val p2 = parseFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        val n2 = p2.genLegal(out, IntArray(256))
        val epMove = (0 until n2).map { out[it] }.firstOrNull { ChessRules.isEnPassant(it) }
        assertTrue(epMove != null)
        p2.makeMove(epMove!!)
        assertEquals(0, p2.board[3 * 8 + 3])   // d5 的黑兵被提走
        assertEquals(ChessRules.makePiece(ChessRules.WHITE, ChessRules.PAWN), p2.board[2 * 8 + 3])
    }

    @Test
    fun promotion() {
        val fen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1"
        val p = parseFen(fen)
        val out = IntArray(256)
        val n = p.genLegal(out, IntArray(256))
        val moves = (0 until n).map { out[it] }.filter { ChessRules.fromOf(it) == 8 }
        assertEquals(4, moves.size) // Q/R/B/N 四种升变
        val toQ = moves.first { ChessRules.promoOf(it) == ChessRules.QUEEN }
        p.makeMove(toQ)
        assertEquals(ChessRules.makePiece(ChessRules.WHITE, ChessRules.QUEEN), p.board[0])
    }

    @Test
    fun aiFindsBackRankMate() {
        // 白方：Kg1、Re1；黑方：Kg8、f7 g7 h7 兵。白走 Re8# 一步杀
        val fen = "6k1/5ppp/8/8/8/8/8/4R1K1 w - - 0 1"
        val p = parseFen(fen)
        val ai = ChessAI(level = 3, seed = 1L)
        val mv = ai.chooseMove(p)
        assertEquals(60, ChessRules.fromOf(mv))   // e1
        assertEquals(4, ChessRules.toOf(mv))      // e8
        val undo = p.makeMove(mv)
        assertTrue(ChessRules.inCheck(p.board, ChessRules.BLACK))
        assertTrue(!p.hasLegalMove())
        p.unmakeMove(mv, undo)
    }
}
