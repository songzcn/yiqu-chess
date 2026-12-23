package com.loomy.yiqu

import com.loomy.yiqu.game.chess.ChessPosition
import com.loomy.yiqu.game.chess.ChessRules
import org.junit.Test

class ChessPerftSuiteTest {
    private fun parseFen(fen: String): ChessPosition {
        val parts = fen.trim().split(Regex("\\s+"))
        val pos = ChessPosition(IntArray(64))
        var r = 0; var c = 0
        for (ch in parts[0]) {
            when {
                ch == '/' -> { r++; c = 0 }
                ch.isDigit() -> c += ch - '0'
                else -> {
                    val side = if (ch.isUpperCase()) ChessRules.WHITE else ChessRules.BLACK
                    val kind = when (ch.uppercaseChar()) {
                        'K' -> ChessRules.KING; 'Q' -> ChessRules.QUEEN; 'R' -> ChessRules.ROOK
                        'B' -> ChessRules.BISHOP; 'N' -> ChessRules.KNIGHT; else -> ChessRules.PAWN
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

    private fun perft(p: ChessPosition, depth: Int): Long {
        if (depth == 0) return 1
        val out = IntArray(256)
        val n = p.genLegal(out, IntArray(256))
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

    private fun sq(i: Int): String = "" + ('a' + (i and 7)) + ('1' + 7 - (i ushr 3))

    @Test
    fun detailPos4() {
        val p = parseFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1")
        val out = IntArray(256)
        val n = p.genLegal(out, IntArray(256))
        var total = 0
        for (i in 0 until n) {
            val mv = out[i]
            val undo = p.makeMove(mv)
            val bOut = IntArray(256)
            val bn = p.genLegal(bOut, IntArray(256))
            val castles = (0 until bn).map { bOut[it] }.filter { ChessRules.isCastle(it) }
            println("white ${sq(ChessRules.fromOf(mv))}${sq(ChessRules.toOf(mv))} -> black replies=$bn castles=${castles.map { sq(ChessRules.fromOf(it)) + sq(ChessRules.toOf(it)) }} rights=${p.castling}")
            total += bn
            p.unmakeMove(mv, undo)
        }
        println("total=$total")
    }

    @Test
    fun perftSuite() {
        data class T(val name: String, val fen: String, val expected: List<Long>)
        val cases = listOf(
            T("pos3", "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", listOf(14, 191, 2812, 43238)),
            T("pos4", "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", listOf(6, 264, 9467)),
            T("pos5", "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", listOf(44, 1486, 62379)),
            T("pos6", "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10", listOf(46, 2079, 89890)),
            T("kiwi", "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", listOf(48, 2039, 97862)),
        )
        for (t in cases) {
            for ((i, exp) in t.expected.withIndex()) {
                val p = parseFen(t.fen)
                val got = perft(p, i + 1)
                println("${t.name} d${i + 1}: got=$got expected=$exp ${if (got == exp) "OK" else "MISMATCH"}")
            }
        }
    }
}
