package com.loomy.yiqu

import com.loomy.yiqu.game.dsq.DsqAI
import com.loomy.yiqu.game.dsq.DsqPosition
import com.loomy.yiqu.game.dsq.DsqRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DouShouQiEngineTest {

    private fun empty(): DsqPosition {
        val p = DsqPosition()
        p.board.fill(0)
        return p
    }

    private fun movesOf(p: DsqPosition, from: Int): Set<Int> {
        val out = IntArray(64)
        val n = DsqRules.genMoves(p.board, p.side, out)
        return (0 until n).filter { (out[it] ushr 6) == from }.map { out[it] and 63 }.toSet()
    }

    @Test
    fun initialPosition() {
        val p = DsqPosition()
        assertEquals(0, p.side)
        assertEquals(DsqRules.makePiece(0, DsqRules.RAT), p.board[6 * 7 + 6])
        assertEquals(DsqRules.makePiece(1, DsqRules.ELEPHANT), p.board[2 * 7 + 6])
        // 初始局面双方各有 8 枚棋子
        assertEquals(16, p.board.count { it != 0 })
    }

    @Test
    fun onlyRatEntersWaterAndLionTigerJump() {
        val p = empty()
        p.side = 0
        p.board[6 * 7 + 6] = DsqRules.makePiece(0, DsqRules.RAT)
        p.board[2 * 7 + 1] = DsqRules.makePiece(0, DsqRules.LION)
        p.board[2 * 7 + 0] = DsqRules.makePiece(0, DsqRules.ELEPHANT)
        // 鼠下水
        var m = movesOf(p, 6 * 7 + 6)
        assertTrue(m.contains(5 * 7 + 6))
        // 象不能下水（(2,0) 向下是 (3,0) 陆地…改用 (3,0)→(4,0) 陆地；把象放在水边：
        p.board.fill(0)
        p.board[3 * 7 + 0] = DsqRules.makePiece(0, DsqRules.ELEPHANT)
        p.board[3 * 7 + 3] = DsqRules.makePiece(0, DsqRules.ELEPHANT)
        // (3,3) 的象四面：(2,3) 陆地、(4,3) 陆地、(3,2) 水、(3,4) 水 → 不能进河
        m = movesOf(p, 3 * 7 + 3)
        assertFalse(m.contains(3 * 7 + 2))
        assertFalse(m.contains(3 * 7 + 4))
        assertTrue(m.contains(2 * 7 + 3))
        // 狮跳河：从 (2,1) 跳过 (3,1)(4,1)(5,1) 到 (6,1)
        p.board.fill(0)
        p.board[2 * 7 + 1] = DsqRules.makePiece(0, DsqRules.LION)
        p.board[2 * 7 + 4] = DsqRules.makePiece(0, DsqRules.TIGER)
        m = movesOf(p, 2 * 7 + 1)
        assertTrue(m.contains(6 * 7 + 1))
        m = movesOf(p, 2 * 7 + 4)
        assertTrue(m.contains(6 * 7 + 4))
        // 河里有鼠（任意一方）时，跳河被挡住
        p.board[4 * 7 + 1] = DsqRules.makePiece(1, DsqRules.RAT)
        m = movesOf(p, 2 * 7 + 1)
        assertFalse(m.contains(6 * 7 + 1))
        // 虎不受影响
        m = movesOf(p, 2 * 7 + 4)
        assertTrue(m.contains(6 * 7 + 4))
        // 狮可以跳河吃对岸的敌子（移除河中的鼠）
        p.board[4 * 7 + 1] = 0
        p.board[6 * 7 + 1] = DsqRules.makePiece(1, DsqRules.CAT)
        m = movesOf(p, 2 * 7 + 1)
        assertTrue(m.contains(6 * 7 + 1))   // 跳河吃掉对岸的猫
        assertFalse(m.contains(4 * 7 + 1))  // 不能停在河里
    }

    @Test
    fun ratElephantRules() {
        // 鼠吃象（陆地）
        var p = empty()
        p.side = 0
        p.board[4 * 7 + 3] = DsqRules.makePiece(0, DsqRules.RAT)
        p.board[4 * 7 + 4] = DsqRules.makePiece(1, DsqRules.ELEPHANT)
        assertTrue(movesOf(p, 4 * 7 + 3).contains(4 * 7 + 4))
        // 象不能吃鼠
        p = empty()
        p.side = 0
        p.board[4 * 7 + 3] = DsqRules.makePiece(0, DsqRules.ELEPHANT)
        p.board[4 * 7 + 4] = DsqRules.makePiece(1, DsqRules.RAT)
        assertFalse(movesOf(p, 4 * 7 + 3).contains(4 * 7 + 4))
        // 水中的鼠不能吃岸上的象
        p = empty()
        p.side = 0
        p.board[4 * 7 + 2] = DsqRules.makePiece(0, DsqRules.RAT)      // 水里
        p.board[4 * 7 + 3] = DsqRules.makePiece(1, DsqRules.ELEPHANT) // 岸上
        assertFalse(movesOf(p, 4 * 7 + 2).contains(4 * 7 + 3))
        // 同级的鼠可以互相吃（岸上的鼠吃水里的鼠）
        p = empty()
        p.side = 0
        p.board[4 * 7 + 0] = DsqRules.makePiece(0, DsqRules.RAT)
        p.board[4 * 7 + 1] = DsqRules.makePiece(1, DsqRules.RAT)
        assertTrue(movesOf(p, 4 * 7 + 0).contains(4 * 7 + 1))
        // 大的吃小的；小的不能吃大的
        p = empty()
        p.side = 0
        p.board[6 * 7 + 2] = DsqRules.makePiece(0, DsqRules.CAT)
        p.board[6 * 7 + 3] = DsqRules.makePiece(1, DsqRules.LION)
        assertFalse(movesOf(p, 6 * 7 + 2).contains(6 * 7 + 3))
        // 同级可吃
        p = empty()
        p.side = 0
        p.board[6 * 7 + 2] = DsqRules.makePiece(0, DsqRules.WOLF)
        p.board[6 * 7 + 3] = DsqRules.makePiece(1, DsqRules.WOLF)
        assertTrue(movesOf(p, 6 * 7 + 2).contains(6 * 7 + 3))
    }

    @Test
    fun trapCaptureByAnyPiece() {
        val p = empty()
        p.side = 0
        p.board[7 * 7 + 3] = DsqRules.makePiece(1, DsqRules.LION)   // 蓝狮在红方陷阱 (7,3)
        p.board[7 * 7 + 2] = DsqRules.makePiece(0, DsqRules.CAT)    // 红猫在 (7,2)
        assertTrue(movesOf(p, 7 * 7 + 2).contains(7 * 7 + 3))
        // 反之，蓝方在红方陷阱外不能以小吃大
        val p2 = empty()
        p2.side = 0
        p2.board[5 * 7 + 3] = DsqRules.makePiece(1, DsqRules.LION)
        p2.board[5 * 7 + 2] = DsqRules.makePiece(0, DsqRules.CAT)
        assertFalse(movesOf(p2, 5 * 7 + 2).contains(5 * 7 + 3))
    }

    @Test
    fun enterDenWinsAndOwnDenBlocked() {
        val p = empty()
        p.side = 0
        p.board[1 * 7 + 3] = DsqRules.makePiece(0, DsqRules.RAT)   // 红鼠在蓝方陷阱上方附近
        p.board[8 * 7 + 4] = DsqRules.makePiece(0, DsqRules.CAT)
        p.board[0 * 7 + 0] = DsqRules.makePiece(1, DsqRules.ELEPHANT)
        // 红鼠 (1,3) → (0,3) 蓝方兽穴
        assertTrue(movesOf(p, 1 * 7 + 3).contains(DsqRules.DEN_TOP))
        // 红方自己的棋子不能进自己的兽穴 (8,3)
        p.board[7 * 7 + 3] = DsqRules.makePiece(0, DsqRules.CAT)
        assertFalse(movesOf(p, 7 * 7 + 3).contains(DsqRules.DEN_BOTTOM))
        // 进兽穴即胜
        val mv = (1 * 7 + 3 shl 6) or DsqRules.DEN_TOP
        p.applyMove(mv)
        assertEquals(0, p.winner)
        assertEquals("进入对方兽穴", p.winReason)
    }

    @Test
    fun aiTakesDenWinAndPlaysLegally() {
        val p = empty()
        p.side = 1
        p.board[1 * 7 + 3] = DsqRules.makePiece(1, DsqRules.WOLF)   // 蓝狼在 (1,3)，下一步可进红方兽穴 (8,3)? 不相邻
        p.board[7 * 7 + 3] = DsqRules.makePiece(1, DsqRules.WOLF)   // 蓝狼在红方 (7,3) → 邻 (8,3) 红方兽穴
        p.board[8 * 7 + 0] = DsqRules.makePiece(0, DsqRules.ELEPHANT)
        val ai = DsqAI(3, seed = 1L)
        val mv = ai.chooseMove(p)
        assertEquals(DsqRules.DEN_BOTTOM, mv and 63)
        assertEquals(7 * 7 + 3, mv ushr 6)

        // AI 自对弈：合法且能终局
        val g = DsqPosition()
        val a0 = DsqAI(1, seed = 3L)
        val a1 = DsqAI(1, seed = 4L)
        var plies = 0
        while (g.winner == -1 && plies < 400) {
            val legal = IntArray(64)
            val n = DsqRules.genMoves(g.board, g.side, legal)
            val m = (if (g.side == 0) a0 else a1).chooseMove(g)
            assertTrue("ai move must be legal", (0 until n).any { legal[it] == m })
            g.applyMove(m)
            plies++
        }
        println("dsq ai game plies=$plies winner=${g.winner} reason=${g.winReason}")
        assertTrue(g.winner != -1)
    }
}
