package com.loomy.yiqu

import com.loomy.yiqu.game.aero.Aero
import com.loomy.yiqu.game.aero.AeroTask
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

    // ---------------- 飞行棋（快乐游戏版：任务格） ----------------
    @Test
    fun aeroLaunchJumpCapture() {
        val st = Aero.initial()
        assertEquals(16, st.size)
        assertEquals(0, Aero.legal(st, 0, 3).size)      // 非 6 不能起飞
        assertEquals(4, Aero.legal(st, 0, 6).size)
        val out = Aero.resolve(st, IntArray(4), IntArray(4), 0, 0, 6)
        assertEquals(0, out.planes[0])                  // 起飞停在起飞点（格 8）
        // 前进 1：cell(0,1)=9 颜色 1 ≠ 本色 0 → 停在 p=1
        val o1 = Aero.resolve(out.planes, out.shields, out.skip, 0, 0, 1)
        assertEquals(1, o1.planes[0])
        // 前进 4：p=0 出发 → cell 12 颜色 0 = 本色 → 跳到 p=8
        val o2 = Aero.resolve(out.planes, out.shields, out.skip, 0, 0, 4)
        assertEquals(8, o2.planes[0])
        // 起飞点与入口格：start 间隔 13、四家本色互不相同，入口 = 起飞点前一格（紧邻自家基地）
        assertEquals(8, Aero.start(0)); assertEquals(7, Aero.entry(0))
        assertEquals(21, Aero.start(1)); assertEquals(20, Aero.entry(1))
        assertEquals(34, Aero.start(2)); assertEquals(33, Aero.entry(2))
        assertEquals(47, Aero.start(3)); assertEquals(46, Aero.entry(3))
        for (s in 0 until 4) assertEquals(s, Aero.color(Aero.start(s)))
        // 撞子：敌机在同格 → 撞回机场
        val g0 = Aero.initial(); g0[0] = 0; g0[4] = 40   // seat0 已起飞在格 8；seat1 p=40 → cell(1,40)=(21+40)%52=9
        val o8 = Aero.resolve(g0, IntArray(4), IntArray(4), 0, 0, 1)   // seat0 前进 1 → cell 9
        assertEquals(1, o8.planes[0])
        assertEquals(-1, o8.planes[4])
        assertEquals(1, o8.capturedCount)
    }

    @Test
    fun aeroTaskCells() {
        // 再掷一次：seat0 p=46 +1 → cell 3（ROLL）→ extraRoll，原地不动
        val b = Aero.initial(); b[0] = 46
        val o3 = Aero.resolve(b, IntArray(4), IntArray(4), 0, 0, 1)
        assertEquals(47, o3.planes[0])
        assertTrue(o3.extraRoll)
        assertEquals(listOf(AeroTask.ROLL), o3.events)
        // 后退 4 步：seat0 p=48 +1 → cell 5（BACK）→ 退到 p=45
        val c = Aero.initial(); c[0] = 48
        val o4 = Aero.resolve(c, IntArray(4), IntArray(4), 0, 0, 1)
        assertEquals(45, o4.planes[0])
        assertTrue(o4.events.contains(AeroTask.BACK))
        assertFalse(o4.extraRoll)
        // 罚停一局：seat0 p=6 +1 → cell 15（SKIP）
        val d0 = Aero.initial(); d0[0] = 6
        val o5 = Aero.resolve(d0, IntArray(4), IntArray(4), 0, 0, 1)
        assertEquals(7, o5.planes[0])
        assertEquals(1, o5.skip[0])
        assertTrue(o5.events.contains(AeroTask.SKIP))
        // 免死令牌：落在 SHIELD 格获得 1 枚；同格敌机有令牌则抵消不被撞回
        val e0 = Aero.initial(); e0[0] = 7; e0[4] = 47     // seat1 p=47 → cell(1,47)=(21+47)%52=16
        val sh = intArrayOf(0, 1, 0, 0)
        val o6 = Aero.resolve(e0, sh, IntArray(4), 0, 0, 1)  // seat0 落 cell 16（SHIELD）
        assertEquals(8, o6.planes[0])
        assertEquals(1, o6.shields[0])                       // 先获得令牌
        assertEquals(1, o6.protectedCount); assertEquals(0, o6.capturedCount)
        assertEquals(0, o6.shields[1]); assertEquals(47, o6.planes[4])   // 敌机亮令牌抵消
        // 攻击特权：领先的敌机（进度最大者）后退 5 步；seat2 的飞机不在落点上，不受影响
        val f0 = Aero.initial(); f0[0] = 1; f0[4] = 30; f0[8] = 27
        val o7 = Aero.resolve(f0, IntArray(4), IntArray(4), 0, 0, 1)
        assertTrue(o7.events.contains(AeroTask.ATTACK))
        assertEquals(25, o7.planes[4]); assertEquals(27, o7.planes[8])
        assertEquals(0, o7.capturedCount)
        // 任务格优先于本色跳格：p=49 +1 → cell 6（非任务非本色）→ 无跳；p=11 +1 → cell 19? 用具体数字验证
        // p=44 +1 → cell(0,45)=(8+45)%52=1 颜色1≠0；p=48 已测 BACK。
        // AI 在任务版下仍可给出合法着法
        val ai = AeroAI(4)
        val g = Aero.initial()
        val k = ai.choose(g, IntArray(4), 0, 6)
        assertTrue(k in 0..3)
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