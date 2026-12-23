package com.loomy.yiqu

import com.loomy.yiqu.game.gomoku.GomokuAI
import com.loomy.yiqu.game.gomoku.GomokuRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GomokuEngineTest {
    private fun idx(r: Int, c: Int) = r * 15 + c

    @Test
    fun winDetection() {
        val b = IntArray(225)
        // 横向 5 子
        for (c in 3..7) b[idx(7, c)] = 1
        assertTrue(GomokuRules.isWinAt(b, idx(7, 5)))
        assertFalse(GomokuRules.isWinAt(b, idx(6, 5)))
        assertEquals(5, GomokuRules.winLine(b, idx(7, 5))!!.size)
        // 竖向
        val b2 = IntArray(225)
        for (r in 2..6) b2[idx(r, 9)] = 2
        assertTrue(GomokuRules.isWinAt(b2, idx(4, 9)))
        // 斜向
        val b3 = IntArray(225)
        for (k in 0..4) b3[idx(3 + k, 3 + k)] = 1
        assertTrue(GomokuRules.isWinAt(b3, idx(5, 5)))
        // 反斜
        val b4 = IntArray(225)
        for (k in 0..5) b4[idx(2 + k, 10 - k)] = 2
        assertTrue(GomokuRules.isWinAt(b4, idx(4, 8)))
        // 4 子不算胜
        val b5 = IntArray(225)
        for (c in 3..6) b5[idx(7, c)] = 1
        assertFalse(GomokuRules.isWinAt(b5, idx(7, 5)))
    }

    @Test
    fun aiBlocksOpenFourAndWins() {
        // 黑（玩家=1）有四子连成一线：AI 白必须堵
        val b = IntArray(225)
        for (c in 3..6) b[idx(7, c)] = 1
        val ai = GomokuAI(level = 2, seed = 1L)
        val mv = ai.chooseMove(b, 2)
        assertTrue("should block at (7,2) or (7,7), got $mv", mv == idx(7, 2) || mv == idx(7, 7))
        // 白自己有四子：AI 白直接成五
        val b2 = IntArray(225)
        for (c in 3..6) b2[idx(5, c)] = 2
        val mv2 = ai.chooseMove(b2, 2)
        assertTrue("should win at end, got $mv2", mv2 == idx(5, 2) || mv2 == idx(5, 7))
    }

    @Test
    fun aiPlaysLegalAndMakesFive() {
        // AI(白, 高难度) vs 随机黑：AI 应能获胜
        val board = IntArray(225)
        val ai = GomokuAI(level = 4, seed = 7L)
        val rnd = Random(8)
        var turn = 1
        var moves = 0
        var winner = 0
        while (moves < 120) {
            if (turn == 1) {
                // 随机黑：80% 落在候选点附近，避免乱下
                val cands = GomokuRules.candidatePoints(board, 1).filter { board[it] == 0 }
                if (cands.isEmpty()) break
                // 偶尔直接用威胁分：简单贪心（防守 AI 的活三）
                val mv = cands[rnd.nextInt(cands.size)]
                board[mv] = 1
                if (GomokuRules.isWinAt(board, mv)) { winner = 1; break }
            } else {
                val t0 = System.nanoTime()
                val mv = ai.chooseMove(board.copyOf(), 2)
                val dt = (System.nanoTime() - t0) / 1_000_000
                assertTrue("legal move", mv in 0..224 && board[mv] == 0)
                board[mv] = 2
                if (GomokuRules.isWinAt(board, mv)) { winner = 2; println("gomoku ai won in ${moves + 1} moves, last move took ${dt}ms"); break }
            }
            turn = 3 - turn
            moves++
        }
        assertEquals("AI should win vs random", 2, winner)
    }

    @Test
    fun aiLevelTiming() {
        val b = IntArray(225)
        b[idx(7, 7)] = 1
        b[idx(7, 8)] = 2
        b[idx(8, 8)] = 1
        b[idx(6, 6)] = 2
        b[idx(8, 7)] = 1
        for (lv in 3..5) {
            val ai = GomokuAI(lv, seed = 3L)
            val t0 = System.nanoTime()
            val mv = ai.chooseMove(b.copyOf(), 2)
            println("gomoku level=$lv move=$mv time=${(System.nanoTime() - t0) / 1_000_000}ms")
            assertTrue(mv in 0..224)
        }
    }
}
