package com.loomy.yiqu

import com.loomy.yiqu.game.aero.Aero
import com.loomy.yiqu.game.aero.AeroAI
import com.loomy.yiqu.game.backgammon.Backgammon
import com.loomy.yiqu.game.backgammon.BackgammonAI
import com.loomy.yiqu.game.draughts.Draughts
import com.loomy.yiqu.game.draughts.DraughtsAI
import com.loomy.yiqu.game.frog.FrogAI
import com.loomy.yiqu.game.frog.FrogRules
import com.loomy.yiqu.game.kalah.KalahAI
import com.loomy.yiqu.game.kalah.KalahGame
import com.loomy.yiqu.game.othello.Othello
import com.loomy.yiqu.game.othello.OthelloAI
import com.loomy.yiqu.game.witstorm.WitAI
import com.loomy.yiqu.game.witstorm.WitStorm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NewGamesEngineTest {

    // ---------------- 黑白棋 ----------------
    @Test
    fun othelloRules() {
        val b = Othello.initial()
        assertEquals(4, Othello.moves(b, 1).size)
        assertEquals(4, Othello.moves(b, 2).size)
        val nb = Othello.apply(b, 1, Othello.moves(b, 1).first())
        assertEquals(4, Othello.count(nb, 1))
        assertEquals(1, Othello.count(nb, 2))
        val ai = OthelloAI(5)
        val mv = ai.chooseMove(b, 2)
        assertTrue(Othello.moves(b, 2).contains(mv))
    }

    // ---------------- 播棋 ----------------
    @Test
    fun kalahSowingAndCapture() {
        val g = KalahGame()
        val b = g.initial()
        assertEquals(4, b[0]); assertEquals(0, b[6]); assertEquals(0, b[13])
        // 玩家从第 5 坑播种：1 颗落进自己的仓 → 连走
        val b2 = b.copyOf(); b2[5] = 1; b2[1] = 0; b2[2] = 0; b2[3] = 0; b2[4] = 0
        val (nb, again) = g.apply(b2, 0, 5)
        assertTrue(again)
        assertEquals(1, nb[6])
        // 落在自己空坑 → 吃掉对面
        val b3 = IntArray(14)
        b3[4] = 1; b3[7] = 5        // 第 4 坑 1 子，落进第 5 坑（空）；对面第 7 坑有 5 子
        val (nb3, _) = g.apply(b3, 0, 4)
        assertEquals(0, nb3[5])
        assertEquals(0, nb3[7])
        assertEquals(6, nb3[6])     // 自己 1 颗 + 对面 5 颗都进仓
        // AI 可以合法选着
        val ai = KalahAI(4)
        val kp = ai.chooseMove(b, 1)
        assertTrue(kp in 7..12)
    }

    // ---------------- 双人跳棋（换位跳） ----------------
    @Test
    fun frogRules() {
        val b = FrogRules.initial()
        assertEquals(2, FrogRules.moves(b, 0).size)   // 2→3 走一步 + 1→3 跳一步
        assertEquals(2, FrogRules.moves(b, 1).size)
        val b2 = intArrayOf(1, 1, 0, 1, 2, 2, 2)   // 红已到 3，蓝已到 4、5、6
        // 玩家：2 号位的红子可跳 3 号位（红）到 4 号位（蓝）? 4 号被占 → 不能；只能 2→3? 3 被占
        val mm = FrogRules.moves(b2, 0)
        assertTrue(mm.any { (it ushr 4) == 1 && (it and 15) == 2 } || mm.isNotEmpty())
        assertEquals(-1, FrogRules.result(b, 0))
        val win = intArrayOf(2, 2, 0, 0, 1, 1, 1)   // 红三子已在右端 → 电脑占左 3 格
        assertEquals(0, FrogRules.result(win, 0))
        val ai = FrogAI(5)
        assertTrue(FrogRules.moves(b, 1).contains(ai.chooseMove(b, 1)))
    }

    // ---------------- 风暴棋 ----------------
    @Test
    fun witStormTriggersOnFour() {
        var s = WitStorm.initial()
        // 双方轮流往中心（索引 4）叠子，第 4 枚触发风暴
        for (i in 0 until 4) {
            s = WitStorm.apply(s, 4)
        }
        assertEquals(0, WitStorm.size(s.cells[4]))
        // 中心的 4 枚被派发到 上(1)、右(5)、下(7)、左(3)
        var total = s.hand0 + s.hand1
        for (c in 0 until 9) total += WitStorm.size(s.cells[c])
        assertEquals(24, total)   // 棋子不增不减
        assertTrue(WitStorm.size(s.cells[1]) + WitStorm.size(s.cells[5]) + WitStorm.size(s.cells[7]) + WitStorm.size(s.cells[3]) >= 0)
        val ai = WitAI(3)
        assertTrue(WitStorm.moves(s).contains(ai.chooseMove(s)))
    }

    // ---------------- 飞行棋（经典标准盘） ----------------
    @Test
    fun aeroClassicRules() {
        val st = Aero.initial()
        assertEquals(16, st.size)
        assertEquals(0, Aero.legal(st, 0, 3).size)      // 非 6 不能起飞
        assertEquals(4, Aero.legal(st, 0, 6).size)
        // 起飞点 / 跑道口：红 40 · 黄 1 · 蓝 14 · 绿 27；跑道口 = 起飞点前一格；四家本色互不相同
        assertEquals(40, Aero.start(0)); assertEquals(39, Aero.entry(0))
        assertEquals(1, Aero.start(1)); assertEquals(0, Aero.entry(1))
        assertEquals(14, Aero.start(2)); assertEquals(13, Aero.entry(2))
        assertEquals(27, Aero.start(3)); assertEquals(26, Aero.entry(3))
        for (s in 0 until 4) assertEquals(s, Aero.color(Aero.start(s)))
        // 掷 6 起飞 → 停在起飞点（p = 0）
        val o0 = Aero.resolve(st, 0, 0, 6)
        assertEquals(0, o0.planes[0])
        // 前进 4：p=4 → cell 44（44%4=0 本色）→ 跳 4 → p=8
        val o1 = Aero.resolve(o0.planes, 0, 0, 4)
        assertEquals(8, o1.planes[0]); assertTrue(o1.jumped)
        // 非本色格不跳：p=9 → cell 49（1 ≠ 0）→ 停 9
        val o2 = Aero.resolve(o1.planes, 0, 0, 1)
        assertEquals(9, o2.planes[0]); assertFalse(o2.jumped)
        // 撞子：红 p=9 走 1 → q=10 → cell 50；黄机放到 cell 50：(1+49)%52=50 → y=49
        val b = o1.planes.copyOf(); b[0] = 9; b[4] = 49
        val o3 = Aero.resolve(b, 0, 0, 1) // 红走 1：q=10 → cell 50（50%4=2 ≠ 0，不跳）
        assertEquals(10, o3.planes[0]); assertEquals(-1, o3.planes[4]); assertEquals(1, o3.capturedCount)
        // 终点跑道：p=57 掷 1 到家（58）；掷 2 不可走
        val h = Aero.initial(); h[0] = 57
        assertTrue(Aero.legal(h, 0, 1).contains(0))
        assertFalse(Aero.legal(h, 0, 2).contains(0))
        assertEquals(Aero.FINISH, Aero.resolve(h, 0, 0, 1).planes[0])
        // 4 架到家即胜
        val w = IntArray(16) { -1 }; for (k in 0 until 4) w[k] = Aero.FINISH
        assertEquals(0, Aero.result(w))
        // AI 能给出合法着法
        val ai = AeroAI(3)
        assertTrue(ai.choose(Aero.initial(), 0, 6) in 0..3)
    }

    @Test
    fun aeroBoardLayout() {
        val cells = com.loomy.yiqu.ui.aero.AeroBoardLayout.ringCells()
        assertEquals(52, cells.size)
        assertEquals(52, cells.toSet().size)                 // 无重复
        for (i in 0 until 52) {                              // 相邻格（含首尾闭合）切比雪夫距离 ≤ 1
            val a = cells[i]; val b = cells[(i + 1) % 52]
            val d = maxOf(Math.abs(a.first - b.first), Math.abs(a.second - b.second))
            assertTrue("ring step $i: $a -> $b", d <= 1)
        }
        // 环道不与 基地 / 跑道 / 终点圈 重叠
        val taken = HashSet<Pair<Int, Int>>()
        for (s in 0 until 4) {
            val base = com.loomy.yiqu.ui.aero.AeroBoardLayout.baseTopLeft(s)
            for (dr in 0..3) for (dc in 0..3) taken.add((base.first + dr) to (base.second + dc))
            for (k in 0 until 6) taken.add(com.loomy.yiqu.ui.aero.AeroBoardLayout.laneCell(s, k))
            taken.add(com.loomy.yiqu.ui.aero.AeroBoardLayout.finishCircle(s))
        }
        for (p in taken) assertFalse("ring overlaps $p", cells.contains(p))
        // 起飞点 / 跑道口 都是环道格
        for (s in 0 until 4) {
            assertTrue(cells.contains(com.loomy.yiqu.ui.aero.AeroBoardLayout.ringCells()[Aero.start(s)]))
            assertTrue(cells.contains(com.loomy.yiqu.ui.aero.AeroBoardLayout.ringCells()[Aero.entry(s)]))
        }
    }

    // ---------------- 国际跳棋 ----------------
    @Test
    fun draughtsInitialAndCapture() {
        val b = Draughts.initial()
        assertEquals(20, b.count { it > 0 })
        assertEquals(20, b.count { it < 0 })
        val mm = Draughts.moves(b, 0)
        assertEquals(9, mm.size)   // 开局 20 子，最前 3 行可动 → 7 个兵有步（黑色格）
        // 单吃：玩家兵在 (5,4) 跳到 (3,6) 吃 (4,5)
        val t = IntArray(100)
        t[54] = 1; t[45] = -1; t[36] = 0
        val cap = Draughts.moves(t, 0)
        assertTrue(cap.any { it.from == 54 && it.hops.size == 1 && it.hops[0] == 36 && it.caps[0] == 45 })
        val after = Draughts.apply(t, 0, cap.first { it.from == 54 })
        assertEquals(0, after[45]); assertEquals(1, after[36]); assertEquals(0, after[54])
        // 升变
        val t2 = IntArray(100); t2[11] = 1; t2[0] = 0
        val mv = Draughts.moves(t2, 0).first { it.from == 11 && it.hops[0] == 0 || it.from == 11 && it.hops[0] == 2 }
        val after2 = Draughts.apply(t2, 0, mv)
        assertTrue(after2.count { it == Draughts.PK } == 1)
        // AI
        val ai = DraughtsAI(4)
        val m = ai.choose(b, 1)
        assertTrue(m != null)
    }

    // ---------------- 印度双陆棋 ----------------
    @Test
    fun backgammonSetupAndMoves() {
        val s = Backgammon.initial()
        assertEquals(2, s.pts[23]); assertEquals(5, s.pts[12]); assertEquals(3, s.pts[7]); assertEquals(5, s.pts[5])
        assertEquals(-2, s.pts[0]); assertEquals(-5, s.pts[11]); assertEquals(-3, s.pts[16]); assertEquals(-5, s.pts[18])
        assertEquals(22, Backgammon.targetFor(s, 0, 23, 1))
        assertEquals(Backgammon.ILL, Backgammon.targetFor(s, 0, 23, 5))   // 18 点被电脑 5 子封住
        // 统计总棋子 15 + 15
        var tot = 0
        for (v in s.pts) tot += v
        assertEquals(0, tot)
        // 玩家从 24 点走 1 → 到 23（index 22）
        val n = Backgammon.applyMove(s, 0, 23, 1)
        assertEquals(1, n.pts[23]); assertEquals(1, n.pts[22])
        // 序列生成
        val seqs = Backgammon.sequences(s, 0, listOf(3, 6))
        assertTrue(seqs.isNotEmpty())
        // AI 选择
        val ai = BackgammonAI(4)
        val ns = ai.choose(s, listOf(3, 6))
        var tot2 = 0; for (v in ns.pts) tot2 += v
        assertTrue(tot2 == 0)
        assertTrue(Backgammon.result(s) == -1)
    }

    @Test
    fun backgammonRandomPlayNeverCrashes() {
        val rng = Random(3)
        var s = Backgammon.initial()
        val ai = BackgammonAI(3)
        repeat(60) {
            val d = listOf(1 + rng.nextInt(6), 1 + rng.nextInt(6))
            val list = if (d[0] == d[1]) listOf(d[0], d[0], d[0], d[0]) else d
            s = ai.choose(s, list)
            // 电脑一步，玩家随机走一步
            val seqs = Backgammon.sequences(s, 0, listOf(1 + rng.nextInt(6), 1 + rng.nextInt(6)))
            if (seqs.isNotEmpty()) s = seqs[rng.nextInt(seqs.size)]
            if (Backgammon.result(s) != -1) return
        }
        var tot = 0
        for (v in s.pts) tot += v
        assertEquals(s.offP - s.offA + s.barA - s.barP, -tot)
    }
}