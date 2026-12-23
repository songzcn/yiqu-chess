package com.loomy.yiqu

import com.loomy.yiqu.game.xiangqi.XiangqiAI
import com.loomy.yiqu.game.xiangqi.XiangqiNotation
import com.loomy.yiqu.game.xiangqi.XiangqiRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiangqiEngineTest {

    private fun perft(board: IntArray, side: Int, depth: Int): Long {
        if (depth == 0) return 1
        val buf = IntArray(256)
        val n = XiangqiRules.genLegal(board, side, buf)
        if (depth == 1) return n.toLong()
        var total = 0L
        for (i in 0 until n) {
            val mv = buf[i]
            val cap = XiangqiRules.makeMove(board, mv)
            total += perft(board, 1 - side, depth - 1)
            XiangqiRules.unmakeMove(board, mv, cap)
        }
        return total
    }

    @Test
    fun perftInitialPosition() {
        val b = XiangqiRules.initialBoard()
        assertEquals(44L, perft(b, XiangqiRules.RED, 1))
        assertEquals(1920L, perft(b, XiangqiRules.RED, 2))
        assertEquals(79666L, perft(b, XiangqiRules.RED, 3))
    }

    @Test
    fun notationBasic() {
        val b = XiangqiRules.initialBoard()
        // 红炮二平五
        assertEquals("炮二平五", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(7 * 9 + 7, 7 * 9 + 4)))
        // 红马二进三
        assertEquals("马二进三", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(9 * 9 + 7, 7 * 9 + 6)))
        // 红车一进一
        assertEquals("车一进一", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(9 * 9 + 8, 8 * 9 + 8)))
        // 红兵七进一（col 2 → 红方第 7 路）
        assertEquals("兵七进一", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(6 * 9 + 2, 5 * 9 + 2)))
        // 黑炮 2 平 5
        assertEquals("炮2平5", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(2 * 9 + 1, 2 * 9 + 4)))
        assertEquals("马8进7", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(0 * 9 + 7, 2 * 9 + 6)))
        assertEquals("卒7进1", XiangqiNotation.moveToChinese(b, XiangqiRules.encode(3 * 9 + 6, 4 * 9 + 6)))
    }

    private fun put(b: IntArray, r: Int, c: Int, side: Int, kind: Int) {
        b[r * 9 + c] = XiangqiRules.makePiece(side, kind)
    }

    @Test
    fun checkmateInOne() {
        val b = IntArray(90)
        put(b, 0, 4, XiangqiRules.BLACK, XiangqiRules.KING)
        put(b, 9, 4, XiangqiRules.RED, XiangqiRules.KING)
        put(b, 5, 0, XiangqiRules.RED, XiangqiRules.ROOK)
        put(b, 1, 8, XiangqiRules.RED, XiangqiRules.ROOK)
        put(b, 4, 4, XiangqiRules.RED, XiangqiRules.PAWN)
        assertFalse(XiangqiRules.inCheck(b, XiangqiRules.BLACK))
        assertFalse(XiangqiRules.kingsFacing(b))
        val mate = XiangqiRules.encode(5 * 9 + 0, 0 * 9 + 0)
        assertTrue(XiangqiRules.isLegal(b, mate, XiangqiRules.RED))
        val ai = XiangqiAI(level = 3, seed = 1L)
        val mv = ai.chooseMove(b, XiangqiRules.RED)
        assertEquals(mate, mv)
        val cap = XiangqiRules.makeMove(b, mv)
        assertTrue(XiangqiRules.inCheck(b, XiangqiRules.BLACK))
        assertFalse(XiangqiRules.hasLegalMove(b, XiangqiRules.BLACK))
        XiangqiRules.unmakeMove(b, mv, cap)
    }

    @Test
    fun aiTakesFreeRook() {
        val b = IntArray(90)
        put(b, 0, 4, XiangqiRules.BLACK, XiangqiRules.KING)
        put(b, 9, 4, XiangqiRules.RED, XiangqiRules.KING)
        put(b, 4, 4, XiangqiRules.RED, XiangqiRules.PAWN)
        put(b, 5, 0, XiangqiRules.RED, XiangqiRules.ROOK)
        put(b, 5, 8, XiangqiRules.BLACK, XiangqiRules.ROOK)
        put(b, 1, 0, XiangqiRules.RED, XiangqiRules.HORSE)
        // 红马 (1,0) 可以跳到 (2,2) 等，黑车在 (5,8)，红车 (5,0) 可以吃黑车（同在第 5 行且中间无子）
        for (level in 1..5) {
            val ai = XiangqiAI(level = level, seed = 3L)
            val mv = ai.chooseMove(b, XiangqiRules.RED)
            assertTrue("level $level chose $mv", XiangqiRules.fromOf(mv) == 5 * 9 + 0 && XiangqiRules.toOf(mv) == 5 * 9 + 8)
        }
    }
}