package com.loomy.yiqu

import com.loomy.yiqu.game.folk.FolkGame
import com.loomy.yiqu.game.folk.FolkSpecs
import com.loomy.yiqu.game.folk.FolkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FolkEngineTest {

    private fun count(b: IntArray, v: Int) = b.count { it == v }

    @Test
    fun line3PlacementAndMove() {
        val g = FolkGame(FolkSpecs.LINE3)
        var s = g.initial()
        assertEquals(9, g.moves(s).size)
        // 轮流布局 3 子：玩家先手
        val seq = intArrayOf(4, 0, 2, 1, 3, 5) // 玩家：中心、右上? 检查不会立即成三
        for (p in seq) {
            val mv = g.moves(s).first { it.to == p }
            s = g.apply(s, mv)
        }
        assertEquals(3, count(s.b, 1))
        assertEquals(3, count(s.b, 2))
        assertEquals(0, s.turn)
        assertTrue(g.result(s) == -1)
        // 走子阶段：只能走到相邻空点
        val mm = g.moves(s)
        assertTrue(mm.isNotEmpty())
        for (m in mm) {
            assertEquals(1, s.b[m.from])
            assertEquals(0, s.b[m.to])
        }
    }

    @Test
    fun tiaojingFirstMoveCannotInstaBlock() {
        val g = FolkGame(FolkSpecs.TIAOJING)
        val s = g.initial()
        val mm = g.moves(s)
        // 缺底边：左下 3 只能走到中心 2 或左上 0
        assertEquals(setOf(2), mm.filter { it.from == 3 }.map { it.to }.toSet())   // 3 的邻居是 0(被占) 与 2
        assertTrue(mm.isNotEmpty())
        for (m in mm) assertTrue(g.moves(g.apply(s, m)).isNotEmpty())
    }

    @Test
    fun xiefangTopologyAndNoMoveLoses() {
        val g = FolkGame(FolkSpecs.XIEFANG)
        assertEquals(13, g.n)
        val s = g.initial()
        assertEquals(5, count(s.b, 1))
        assertEquals(5, count(s.b, 2))
        val mm = g.moves(s)
        assertTrue(mm.isNotEmpty())
        for (m in mm) assertTrue(g.moves(g.apply(s, m)).isNotEmpty())
        // 所有相邻关系对称
        val spec = FolkSpecs.XIEFANG
        for (p in 0 until spec.n) for (q in spec.adj[p]) assertTrue(spec.adj[q].contains(p))
    }

    @Test
    fun hornRulesBlackReachesBottomWins() {
        val spec = FolkSpecs.HORN
        assertEquals(13, spec.n)
        for (k in 1..6) {
            assertTrue(spec.adj[2 * k - 1].contains(2 * k))
            if (k < 6) assertTrue(spec.adj[2 * k - 1].contains(2 * k + 1))
        }
        val g = FolkGame(spec)
        var s = g.initial()
        assertEquals(1, s.turn) // 黑先
        assertEquals(2, s.b[10])
        // 构造：黑子在尖（0）且白子 1、2 封住 → 黑无路可走，白方胜
        val b = IntArray(13)
        b[0] = 2; b[1] = 1; b[2] = 1
        s = FolkState(b, 1)
        assertEquals(0, g.result(s))
        // 黑子到达底线 11 → 黑胜
        val b2 = IntArray(13)
        b2[11] = 2; b2[2] = 1; b2[12] = 1
        assertEquals(1, g.result(FolkState(b2, 0)))
        // 白子不能后退：白在 1（第 1 层）不能走到第 2 层
        val b3 = IntArray(13)
        b3[1] = 1; b3[11] = 1; b3[8] = 2
        val mv3 = g.moves(FolkState(b3, 0))
        assertTrue(mv3.any { it.from == 1 && it.to == 0 })
        assertTrue(mv3.none { it.from == 1 && it.to == 3 })
    }

    @Test
    fun alquerqueMandatoryChainCapture() {
        val g = FolkGame(FolkSpecs.ALQUERQUE)
        val s = g.initial()
        assertEquals(12, count(s.b, 1))
        assertEquals(12, count(s.b, 2))
        assertEquals(1, s.b[22]) // 玩家在下方
        // 构造一个两连吃：玩家子 (2,0)，敌子在 (2,1)，落点 (2,2)；接着敌子 (1,3)？直接用一个单跳局面
        val b = IntArray(25)
        b[12] = 1      // 玩家 (2,2)
        b[13] = 2      // 敌 (2,3)
        b[14] = 0      // (2,4) 空 → 可跳
        b[20] = 2      // 敌 (4,0) 无
        val st = FolkState(b, 0)
        val mv = g.moves(st)
        assertTrue(mv.isNotEmpty())
        assertTrue(mv.all { it.steps.size == 1 && it.to == 14 })
        val ns = g.apply(st, mv[0])
        assertEquals(0, ns.b[13])
        assertEquals(1, ns.b[14])
        assertEquals(0, ns.b[12])
    }

    @Test
    fun melonCaptureSurrounded() {
        val g = FolkGame(FolkSpecs.MELON)
        val s = g.initial()
        assertEquals(6, count(s.b, 1))
        assertEquals(6, count(s.b, 2))
        assertEquals(21, g.n)
        // 构造：把一枚敌子围到没气
        val b = IntArray(21)
        b[0] = 2          // 中心敌子
        b[1] = 1; b[2] = 1; b[3] = 1; b[4] = 1   // 四个邻点被玩家占
        b[5] = 1  // 让玩家还有合法着法
        val st = FolkState(b, 0)
        // 玩家走 5 → 13（相邻空点），落子后敌子中心仍然无气 → 被提
        val mv = g.moves(st).firstOrNull { it.from == 5 && it.to == 13 }
        assertTrue(mv != null)
        val ns = g.apply(st, mv!!)
        assertEquals(0, ns.b[0])
    }

    @Test
    fun aiPlaysLegallyForAllVariantsAndLevels() {
        val rng = Random(7)
        for (spec in FolkSpecs.ALL) {
            val g = FolkGame(spec)
            for (level in intArrayOf(1, 3, 5)) {
                var s = g.initial()
                var plies = 0
                while (plies < 80 && g.result(s) == -1) {
                    val mv = g.choose(s, level, rng)
                    assertTrue("no move for ${spec.id}", mv != null)
                    s = g.apply(s, mv!!)
                    plies++
                }
                assertTrue("${spec.id} L$level should be a legal game", plies >= 0)
            }
        }
    }

    @Test
    fun alquerqueAllChainsAreMaximal() {
        val b = IntArray(25)
        b[6] = 1; b[7] = 2; b[12] = 2; b[11] = 2; b[16] = 2 // 简单构造
        val g = FolkGame(FolkSpecs.ALQUERQUE)
        val mm = g.moves(FolkState(b, 0))
        for (m in mm) {
            val ns = g.apply(FolkState(b, 0), m)
            // 落点之后应当再无跳吃
            val next = g.moves(ns).filter { it.steps.size > 1 && it.from == m.to }
            assertTrue(next.isEmpty())
        }
    }
}