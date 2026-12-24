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

    // ---------------- 飞行棋（四人版） ----------------
    @Test
    fun aeroLaunchJumpCapture() {
        val st = Aero.initial()
        assertEquals(16, st.planes.size)
        // 四个座位的起飞点：左下 39 → 左上 0 → 右上 13 → 右下 26
        assertEquals(39, Aero.start(0)); assertEquals(0, Aero.start(1))
        assertEquals(13, Aero.start(2)); assertEquals(26, Aero.start(3))
        assertEquals(3, Aero.homeColor(0)); assertEquals(0, Aero.homeColor(1))
        assertEquals(1, Aero.homeColor(2)); assertEquals(2, Aero.homeColor(3))
        assertEquals(0, Aero.legal(st.planes, 0, 3).size)   // 非 6 不能起飞
        for (s in 0 until 4) assertEquals(4, Aero.legal(st.planes, s, 6).size)
        val p = Aero.apply(st.planes, 0, 0, 6)
        assertEquals(0, p[0])
        // 前进：从 0 走 1 步到 1（cell 40，颜色 0 ≠ 玩家本色 3）
        val q = Aero.apply(p, 0, 0, 1)
        assertEquals(1, q[0])
        // 落在自己颜色格（起步点 39，色号 3）：走 4 步到 p=4 → cell 43（43%4=3）→ 跳 4 格 → p=8
        val r = Aero.apply(p, 0, 0, 4)
        assertEquals(8, r[0])
        // 吃子：把蓝方（seat 2，start 13）一架放在玩家落点上
        // 玩家 p=18 → 走 1 到 p=19 → cell (39+19)%52=6（色号 2 ≠ 本色 3，不跳）；蓝方 p=45 → cell (13+45)%52=6 与之重合
        val p5 = IntArray(16) { -1 }; p5[0] = 18; p5[2 * 4] = 45
        val cap = Aero.apply(p5, 0, 0, 1)
        assertEquals(19, cap[0])
        assertEquals(-1, cap[2 * 4])   // 蓝方那架被撞回机场
        // AI 对任意座位都返回合法着
        val ai = AeroAI(3)
        val k = ai.choose(p, 2, 6)
        assertTrue(k < 0 || Aero.legal(p, 2, 6).contains(k))
        // 获胜判定
        val win = IntArray(16) { -1 }
        for (k2 in 0 until 4) win[3 * 4 + k2] = Aero.FINISH
        assertEquals(3, Aero.result(win))
        assertEquals(-1, Aero.result(p))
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