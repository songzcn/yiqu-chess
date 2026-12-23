package com.loomy.yiqu

import com.loomy.yiqu.game.tictactoe.TttAI
import com.loomy.yiqu.game.tictactoe.TttRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TicTacToeEngineTest {

    @Test
    fun statusDetection() {
        assertEquals(0, TttRules.status(intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0)))
        assertEquals(1, TttRules.status(intArrayOf(1, 1, 1, 0, 0, 0, 0, 0, 0)))
        assertEquals(2, TttRules.status(intArrayOf(0, 0, 2, 0, 0, 2, 0, 0, 2)))
        assertEquals(3, TttRules.status(intArrayOf(1, 2, 1, 1, 2, 2, 2, 1, 1)))
        assertTrue(TttRules.winLine(intArrayOf(0, 0, 2, 0, 2, 0, 2, 0, 0))!!.contentEquals(intArrayOf(2, 4, 6)))
    }

    @Test
    fun aiTakesWinAndBlocks() {
        val ai = TttAI(5, seed = 1L)
        // O（2）已有两子连线，应直接取胜
        val b = intArrayOf(2, 2, 0, 0, 0, 0, 0, 0, 0)
        assertEquals(2, ai.chooseMove(b, 2))
        // X（1）威胁成三，O 必须堵
        val b2 = intArrayOf(1, 1, 0, 0, 0, 0, 0, 0, 2)
        assertEquals(2, ai.chooseMove(b2, 2))
    }

    @Test
    fun perfectAiNeverLoses() {
        val rnd = Random(5)
        for (round in 0 until 300) {
            // 随机对手（随机失误的 AI1）执 X 先手，大师级 AI 执 O
            val ai = TttAI(5, seed = 100L + round)
            val opp = TttAI(1, seed = 200L + round)
            val b = IntArray(9)
            var turn = 1
            while (TttRules.status(b) == 0) {
                val mv = if (turn == 1) opp.chooseMove(b, 1) else ai.chooseMove(b, 2)
                assertTrue(b[mv] == 0)
                b[mv] = turn
                turn = 3 - turn
            }
            val st = TttRules.status(b)
            assertTrue("perfect AI must never lose (round $round, status $st)", st != 1)
            assertFalse(st == 0)
            // 大师执 X 先手对随机 O：应不败（实际必胜或平）
            val b2 = IntArray(9)
            val aiX = TttAI(5, seed = 300L + round)
            val oppO = TttAI(1, seed = 400L + round)
            var t2 = 1
            while (TttRules.status(b2) == 0) {
                val mv = if (t2 == 1) aiX.chooseMove(b2, 1) else oppO.chooseMove(b2, 2)
                b2[mv] = t2
                t2 = 3 - t2
            }
            val st2 = TttRules.status(b2)
            assertTrue("perfect AI (X) must not lose", st2 != 2 && st2 != 0)
        }
    }
}
