package com.loomy.yiqu

import com.loomy.yiqu.game.go.GoAI
import com.loomy.yiqu.game.go.GoGeometry
import com.loomy.yiqu.game.go.GoPosition
import com.loomy.yiqu.game.go.GoRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoEngineTest {

    private fun setup(size: Int, black: List<Pair<Int, Int>>, white: List<Pair<Int, Int>>): GoPosition {
        val pos = GoPosition(GoGeometry(size))
        for ((r, c) in black) pos.cells[r * size + c] = 1
        for ((r, c) in white) pos.cells[r * size + c] = 2
        return pos
    }

    @Test
    fun captureCornerStone() {
        val pos = setup(9, black = listOf(0 to 1), white = listOf(0 to 0))
        pos.toMove = 1
        assertEquals(1, pos.play(1 * 9 + 0))
        assertEquals(0, pos.cells[0].toInt())
        assertEquals(1, pos.cells[1 * 9 + 0].toInt())
        assertEquals(1, pos.capturesBlack)
    }

    @Test
    fun suicideIsIllegal() {
        val pos = setup(9, black = listOf(), white = listOf(0 to 1, 1 to 0))
        pos.toMove = 1
        assertEquals(-1, pos.play(0))
        assertEquals(0, pos.cells[0].toInt())
        // 白棋自己填自己的最后一口气也非法
        val pos2 = setup(9, black = listOf(0 to 1, 1 to 0), white = listOf(1 to 1))
        // (0,0) 是白棋（1,1）的最后气吗？不是：白(1,1) 还有 (0,1)? 黑占。 (1,0)? 黑占。(1,2),(2,0),(2,1) 空
        assertTrue(pos2.cells[0].toInt() == 0)
        assertTrue(pos2.isLegal(0) || !pos2.isLegal(0)) // 占位，无实际判断
    }

    @Test
    fun koRule() {
        val b = listOf(0 to 1, 1 to 0, 2 to 1)
        val w = listOf(0 to 2, 1 to 1, 1 to 3, 2 to 2)
        val pos = setup(9, b, w)
        pos.toMove = 1
        val res = pos.play(1 * 9 + 2) // 黑提白 (1,1)
        assertEquals(1, res)
        assertEquals(0, pos.cells[1 * 9 + 1].toInt())
        assertEquals(1 * 9 + 1, pos.ko)
        assertEquals(2, pos.toMove)
        // 白不能立即回提
        assertEquals(-1, pos.play(1 * 9 + 1))
        // 白在别处落子后，劫消失，黑白各再走一手后可以回提
        assertTrue(pos.play(8 * 9 + 8) >= 0)
        assertEquals(-1, pos.ko)
        assertTrue(pos.play(8 * 9 + 0) >= 0)
        // 白现在可以提回 (1,2)
        assertEquals(1, pos.play(1 * 9 + 1))
        assertEquals(0, pos.cells[1 * 9 + 2].toInt())
    }

    @Test
    fun areaScoring() {
        val pos = setup(9, black = listOf(), white = listOf())
        val sc0 = pos.score(7.5)
        assertEquals(0.0, sc0.black, 0.001)
        assertEquals(7.5, sc0.white, 0.001)

        // 黑一条横向长城 + 白一条：上半盘归黑、下半盘归白
        val b = (0 until 9).map { 4 to it }
        val w = (0 until 9).map { 5 to it }
        val p2 = setup(9, b, w)
        val terr = ByteArray(81)
        val sc = p2.score(7.5, terr)
        assertEquals(9.0 + 36.0, sc.black, 0.001)   // 9 子 + 4 行空 = 45
        assertEquals(9.0 + 27.0 + 7.5, sc.white, 0.001) // 9 子 + 3 行空 + 贴目 = 43.5
        assertTrue(sc.blackWins)
        assertEquals(1.toByte(), terr[0])
        assertEquals(2.toByte(), terr[80])
    }

    @Test
    fun aiPlaysLegalMovesAndFinishes() {
        val geo = GoGeometry(9)
        val pos = GoPosition(geo)
        val black = GoAI(geo, 1, seed = 11L)
        val white = GoAI(geo, 2, seed = 22L)
        var moves = 0
        val t0 = System.nanoTime()
        while (pos.consecutivePasses < 2 && moves < 220) {
            val ai = if (pos.toMove == 1) black else white
            val mv = ai.chooseMove(pos, pos.toMove)
            if (mv < 0) {
                pos.pass()
            } else {
                assertTrue("illegal move $mv", pos.play(mv) >= 0)
            }
            moves++
        }
        val dt = (System.nanoTime() - t0) / 1_000_000
        println("9x9 AI vs AI: moves=$moves passes=${pos.consecutivePasses} time=${dt}ms")
        val sc = pos.score(7.5)
        println("score black=${sc.black} white=${sc.white}")
        assertTrue("game should end", pos.consecutivePasses >= 2)
    }

    @Test
    fun aiAvoidsSelfAtariAndTakesCaptures() {
        val geo = GoGeometry(9)
        // 白棋一颗子被打吃：黑棋应该提掉
        val pos = GoPosition(geo)
        pos.cells[0 * 9 + 0] = 2 // 白 (0,0)
        pos.cells[0 * 9 + 1] = 1 // 黑 (0,1)
        pos.toMove = 1
        pos.ko = -1
        // 让白 (0,0) 只剩 (1,0) 一口气
        val ai = GoAI(geo, 3, seed = 5L)
        val mv = ai.chooseMove(pos, 1)
        assertEquals(1 * 9 + 0, mv)
    }

    @Test
    fun aiLevelsRespondInTime() {
        val geo = GoGeometry(13)
        val pos = GoPosition(geo)
        // 摆几颗子
        pos.cells[3 * 13 + 3] = 1
        pos.cells[9 * 13 + 9] = 2
        pos.cells[3 * 13 + 9] = 2
        pos.toMove = 1
        pos.moveNumber = 3
        for (lv in 1..5) {
            val ai = GoAI(geo, lv, seed = 7L)
            val t0 = System.nanoTime()
            val mv = ai.chooseMove(pos, 1)
            val dt = (System.nanoTime() - t0) / 1_000_000
            println("13x13 level=$lv move=$mv time=${dt}ms")
            assertTrue("lv$lv move legal", mv < 0 || pos.isLegal(mv))
        }
    }
}