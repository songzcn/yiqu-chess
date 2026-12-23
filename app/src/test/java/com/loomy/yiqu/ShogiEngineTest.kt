package com.loomy.yiqu

import com.loomy.yiqu.game.shogi.ShogiAI
import com.loomy.yiqu.game.shogi.ShogiNotation
import com.loomy.yiqu.game.shogi.ShogiPosition
import com.loomy.yiqu.game.shogi.ShogiRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShogiEngineTest {

    private fun perft(p: ShogiPosition, depth: Int): Long {
        if (depth == 0) return 1
        val out = IntArray(600)
        val n = p.genLegal(out, IntArray(600))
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

    @Test
    fun perftInitial() {
        val p = ShogiPosition()
        assertEquals(30L, perft(p, 1))
        assertEquals(900L, perft(p, 2))
        assertEquals(25470L, perft(p, 3))
    }

    @Test
    fun pawnDropRestrictions() {
        val p = ShogiPosition()
        p.hand[0][0] = 1   // 先手手持一枚歩
        p.board[6 * 9 + 3] = 0   // 让第 4 列（col 3）没有先手歩
        // 先手在 5 列（col 4）已有歩（5七，row 6）→ 5 列不能再打歩；col 3 可以打
        val out = IntArray(600)
        val n = p.genLegal(out, IntArray(600))
        val dropsCol4 = (0 until n).map { out[it] }
            .filter { ShogiRules.isDrop(it) && (ShogiRules.fromOf(it) - 81) == 0 && ShogiRules.toOf(it) % 9 == 4 }
        assertTrue(dropsCol4.isEmpty())
        val dropsCol3 = (0 until n).map { out[it] }
            .filter { ShogiRules.isDrop(it) && (ShogiRules.fromOf(it) - 81) == 0 && ShogiRules.toOf(it) % 9 == 3 }
        assertTrue(dropsCol3.isNotEmpty())

        // 歩不能打在最底线（row 0）
        val p2 = ShogiPosition()
        p2.hand[0][0] = 1
        val n2 = p2.genLegal(out, IntArray(600))
        val lastRankDrops = (0 until n2).map { out[it] }
            .filter { ShogiRules.isDrop(it) && (ShogiRules.fromOf(it) - 81) == 0 && ShogiRules.toOf(it) / 9 == 0 }
        assertTrue(lastRankDrops.isEmpty())
        // 桂不能打在最下两线
        p2.hand[0][0] = 0
        p2.hand[0][2] = 1
        val n3 = p2.genLegal(out, IntArray(600))
        val knightDrops = (0 until n3).map { out[it] }
            .filter { ShogiRules.isDrop(it) && (ShogiRules.fromOf(it) - 81) == 2 }
        assertTrue(knightDrops.isNotEmpty())
        assertTrue(knightDrops.none { ShogiRules.toOf(it) / 9 <= 1 })
    }

    @Test
    fun promotionRules() {
        // 先手歩在 5二（row 1）前进到 5一（row 0）必须升变
        val p = ShogiPosition()
        p.board.fill(0)
        p.board[1 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.P)
        p.board[8 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.K)
        p.board[0 * 9 + 0] = ShogiRules.makePiece(1, ShogiRules.K)
        p.side = 0
        val out = IntArray(600)
        val n = p.genLegal(out, IntArray(600))
        val pawnMoves = (0 until n).map { out[it] }.filter { ShogiRules.fromOf(it) == 1 * 9 + 4 }
        assertEquals(1, pawnMoves.size)
        assertTrue(ShogiRules.isPromote(pawnMoves[0]))
        assertEquals(4, ShogiRules.toOf(pawnMoves[0]))

        // 先手銀在 5三（row 2）进入升变区，可选升变或不变
        val p2 = ShogiPosition()
        p2.board.fill(0)
        p2.board[2 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.S)
        p2.board[8 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.K)
        p2.board[0 * 9 + 0] = ShogiRules.makePiece(1, ShogiRules.K)
        p2.side = 0
        val n2 = p2.genLegal(out, IntArray(600))
        val silverMoves = (0 until n2).map { out[it] }.filter { ShogiRules.fromOf(it) == 2 * 9 + 4 && ShogiRules.toOf(it) == 1 * 9 + 4 }
        assertEquals(2, silverMoves.size)
        assertTrue(silverMoves.any { ShogiRules.isPromote(it) })
        assertTrue(silverMoves.any { !ShogiRules.isPromote(it) })
    }

    @Test
    fun captureGoesToHandAndCanDrop() {
        val p = ShogiPosition()
        p.board.fill(0)
        p.board[4 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.R)   // 先手飛 5五
        p.board[2 * 9 + 4] = ShogiRules.makePiece(1, ShogiRules.P)   // 后手歩 5三
        p.board[8 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.K)
        p.board[0 * 9 + 0] = ShogiRules.makePiece(1, ShogiRules.K)
        p.side = 0
        val out = IntArray(600)
        val n = p.genLegal(out, IntArray(600))
        val mv = (0 until n).map { out[it] }.first { ShogiRules.fromOf(it) == 4 * 9 + 4 && ShogiRules.toOf(it) == 2 * 9 + 4 }
        val undo = p.makeMove(mv)
        assertEquals(1, p.hand[0][0])  // 先手得到一枚歩
        assertEquals(ShogiRules.makePiece(0, ShogiRules.R), p.board[2 * 9 + 4])
        p.unmakeMove(mv, undo)
        assertEquals(0, p.hand[0][0])
        assertEquals(ShogiRules.makePiece(1, ShogiRules.P), p.board[2 * 9 + 4])
        assertEquals(ShogiRules.makePiece(0, ShogiRules.R), p.board[4 * 9 + 4])
    }

    @Test
    fun notationAndCheckmateDrop() {
        // 頭金：后手王 5一，先手銀 4三 保护 5二，先手手中一枚金，白走 金打5二 → 将死
        val p = ShogiPosition()
        p.board.fill(0)
        p.board[0 * 9 + 4] = ShogiRules.makePiece(1, ShogiRules.K)   // 后手王 5一
        p.board[2 * 9 + 3] = ShogiRules.makePiece(0, ShogiRules.S)   // 先手銀 4三
        p.board[8 * 9 + 4] = ShogiRules.makePiece(0, ShogiRules.K)   // 先手王 5九
        p.hand[0][4] = 1                                             // 先手手持金一枚
        p.side = 0
        val ai = ShogiAI(level = 3, seed = 1L)
        val mv = ai.chooseMove(p)
        assertTrue(ShogiRules.isDrop(mv))
        assertEquals(81 + 4, ShogiRules.fromOf(mv))   // 金打入
        assertEquals(1 * 9 + 4, ShogiRules.toOf(mv))   // 5二
        assertTrue(p.inCheck() == false)
        val undo = p.makeMove(mv)
        assertTrue(p.inCheck())          // 后手被将军
        assertFalse(p.hasLegalMove())    // 将死
        p.unmakeMove(mv, undo)
        assertEquals("5二金打", ShogiNotation.toNotation(p.board, mv))
    }

    @Test
    fun aiSelfPlayIsLegal() {
        val p = ShogiPosition()
        val a0 = ShogiAI(2, seed = 7L)
        val a1 = ShogiAI(2, seed = 8L)
        var plies = 0
        val t0 = System.nanoTime()
        while (plies < 80) {
            val mover = p.side
            val ai = if (mover == 0) a0 else a1
            val mv = ai.chooseMove(p)
            assertTrue("should have a move", mv >= 0)
            val legal = IntArray(600)
            val n = p.genLegal(legal, IntArray(600))
            assertTrue("ai move must be legal", (0 until n).any { legal[it] == mv })
            p.makeMove(mv)
            plies++
            if (!p.hasLegalMove()) break
        }
        println("shogi self-play plies=$plies time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }
}
