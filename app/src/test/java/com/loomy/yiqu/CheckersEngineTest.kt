package com.loomy.yiqu

import com.loomy.yiqu.game.checkers.CheckerAI
import com.loomy.yiqu.game.checkers.CheckerBoard
import com.loomy.yiqu.game.checkers.CheckerPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckersEngineTest {

    @Test
    fun boardTopology() {
        assertEquals(121, CheckerBoard.N)
        assertEquals(10, CheckerBoard.tipBottom.size)
        assertEquals(10, CheckerBoard.tipTop.size)
        // 每个孔位最多 6 个相邻孔
        for (p in 0 until CheckerBoard.N) {
            var c = 0
            for (d in 0..5) if (CheckerBoard.nb[p][d] >= 0) c++
            assertTrue(c in 2..6)
        }
        // 中央六边形 61 个孔：|x|,|y|,|z| <= 4
        var hex = 0
        for (p in 0 until CheckerBoard.N) {
            if (Math.abs(CheckerBoard.xs[p]) <= 4 && Math.abs(CheckerBoard.ys[p]) <= 4 && Math.abs(CheckerBoard.zs[p]) <= 4) hex++
        }
        assertEquals(61, hex)
    }

    @Test
    fun initialMovesAndJumpChain() {
        val pos = CheckerPosition()
        val out = IntArray(800)
        val n = CheckerBoard.genMoves(pos.cells, 0, out)
        assertTrue(n > 0)
        // 初始时下方角最前排能向中间走一步
        val front = (0 until CheckerBoard.N).first { CheckerBoard.ys[it] == 5 && CheckerBoard.xs[it] == -1 }
        val dests = CheckerBoard.destinations(pos.cells, front).toSet()
        assertEquals(setOf(CheckerBoard.idx(-1, 4), CheckerBoard.idx(0, 4)), dests) // 斜前与正前的两个空位
        // 连跳： (0,0) 跳过 (1,0) 到 (2,0)，再跳过 (2,1) 到 (2,2)
        val cells = IntArray(CheckerBoard.N)
        val a = CheckerBoard.idx(0, 0)
        val b = CheckerBoard.idx(1, 0)
        val c = CheckerBoard.idx(2, 1)
        cells[a] = 1
        cells[b] = 2
        cells[c] = 2
        val ds = CheckerBoard.destinations(cells, a).toSet()
        assertTrue(ds.contains(CheckerBoard.idx(2, 0)))
        assertTrue(ds.contains(CheckerBoard.idx(2, 2)))  // 连跳
        // 相邻空位也可以走一步
        assertTrue(ds.contains(CheckerBoard.idx(-1, 1)))
    }

    @Test
    fun winDetection() {
        val pos = CheckerPosition(true)
        // 把玩家 0 的 10 枚棋子放进上方角（但少一枚，不应判胜）
        for ((i, g) in CheckerBoard.tipTop.withIndex()) {
            if (i < 9) pos.cells[g] = 1
        }
        assertFalse(CheckerBoard.isWin(pos.cells, 0))
        pos.cells[CheckerBoard.tipTop[9]] = 1
        assertTrue(CheckerBoard.isWin(pos.cells, 0))
        // 玩家 1（电脑）的棋子在下方角 → 不冲突
        assertFalse(CheckerBoard.isWin(pos.cells, 1))
    }

    @Test
    fun aiPlaysLegalAndFinishes() {
        val pos = CheckerPosition()
        val a0 = CheckerAI(1, seed = 11L)
        val a1 = CheckerAI(2, seed = 22L)
        var plies = 0
        val t0 = System.nanoTime()
        val seen = HashMap<Long, Int>()
        var repeated = false
        while (pos.winner == -1 && plies < 400) {
            val ai = if (pos.side == 0) a0 else a1
            val mv = ai.chooseMove(pos)
            assertTrue("move should exist", mv >= 0)
            val legal = IntArray(800)
            val n = CheckerBoard.genMoves(pos.cells, pos.side, legal)
            assertTrue("ai move must be legal", (0 until n).any { legal[it] == mv })
            pos.applyMove(mv)
            plies++
            val k = pos.key()
            val cnt = (seen[k] ?: 0) + 1
            seen[k] = cnt
            if (cnt >= 3) { repeated = true; break }
        }
        println("checkers ai game plies=$plies winner=${pos.winner} repeated=$repeated time=${(System.nanoTime() - t0) / 1_000_000}ms")
        assertTrue("game should finish or repeat", pos.winner != -1 || repeated)
    }

    @Test
    fun aiLevelTiming() {
        val pos = CheckerPosition()
        for (lv in listOf(3, 5)) {
            val ai = CheckerAI(lv, seed = 5L)
            val t0 = System.nanoTime()
            val mv = ai.chooseMove(pos)
            val dt = (System.nanoTime() - t0) / 1_000_000
            println("checkers level=$lv first move=$mv time=${dt}ms")
            assertTrue(mv >= 0)
        }
    }
}
