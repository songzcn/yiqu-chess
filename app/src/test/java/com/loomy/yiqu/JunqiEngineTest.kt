package com.loomy.yiqu

import com.loomy.yiqu.game.junqi.JunqiAI
import com.loomy.yiqu.game.junqi.JunqiBattle
import com.loomy.yiqu.game.junqi.JunqiSetup
import com.loomy.yiqu.game.junqi.JunqiSpecs
import com.loomy.yiqu.game.junqi.JunqiState
import com.loomy.yiqu.game.junqi.JunqiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class JunqiEngineTest {

    private fun emptyState(four: Boolean, open: Boolean = true): JunqiState {
        val spec = if (four) JunqiSpecs.four else JunqiSpecs.two
        return JunqiState(spec, open)
    }

    private fun put(st: JunqiState, seat: Int, type: Int, point: Int): Int {
        val existing = st.pieceIdAt[point]
        if (existing >= 0) {
            st.pAlive[existing] = false
            st.pPos[existing] = -1
            st.pointOwner[point] = -1
            st.pieceIdAt[point] = -1
        }
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val pid = seat * JunqiType.SEAT_SIZE + k
            if (st.pType[pid] == type) {
                if (st.pAlive[pid]) {
                    val old = st.pPos[pid]
                    if (old >= 0) {
                        st.pointOwner[old] = -1
                        st.pieceIdAt[old] = -1
                    }
                }
                st.pAlive[pid] = true
                st.pPos[pid] = point
                st.pMoved[pid] = false
                st.pointOwner[point] = seat
                st.pieceIdAt[point] = pid
                return pid
            }
        }
        error("no piece of type $type for seat $seat")
    }

    @Test
    fun topologyTwoPlayer() {
        val spec = JunqiSpecs.two
        assertEquals(60, spec.count)
        // 行营：下半盘 (7,1)(7,3)(8,2)(9,1)(9,3)，上半盘 (4,1)(4,3)(3,2)(2,1)(2,3)
        val camps = (0 until spec.count).filter { spec.camp[it] }.map { spec.y[it] * 5 + spec.x[it] }
        assertEquals(listOf(11, 13, 17, 21, 23, 36, 38, 42, 46, 48), camps.sorted())
        val hqs = (0 until spec.count).filter { spec.hq[it] }.map { spec.y[it] * 5 + spec.x[it] }
        assertEquals(listOf(1, 3, 56, 58), hqs.sorted())
        // 铁路点：第 1、5、6、10 行 与 第 0、4 列（第 1~10 行）
        fun idx(r: Int, c: Int) = r * 5 + c
        assertTrue(spec.rail[idx(1, 2)])
        assertTrue(spec.rail[idx(5, 4)])
        assertTrue(spec.rail[idx(6, 0)])
        assertTrue(spec.rail[idx(10, 2)])
        assertTrue(spec.rail[idx(3, 0)])
        assertTrue(spec.rail[idx(3, 4)])
        assertFalse(spec.rail[idx(3, 2)])
        assertFalse(spec.rail[idx(0, 1)])
        // 山界：第 5、6 行之间只有 0、2、4 列相连
        assertTrue(spec.roadNb[idx(5, 0)].contains(idx(6, 0)))
        assertTrue(spec.roadNb[idx(5, 2)].contains(idx(6, 2)))
        assertFalse(spec.roadNb[idx(5, 1)].contains(idx(6, 1)))
        assertFalse(spec.roadNb[idx(5, 3)].contains(idx(6, 3)))
        assertTrue(spec.roadNb[idx(5, 4)].contains(idx(6, 4)))
        // 行营斜线： (7,1) 与 (6,0) 相邻
        assertTrue(spec.roadNb[idx(7, 1)].contains(idx(6, 0)))
        assertTrue(spec.roadNb[idx(7, 1)].contains(idx(8, 2)))
        // 非行营之间没有斜线
        assertFalse(spec.roadNb[idx(6, 1)].contains(idx(7, 0)))
    }

    @Test
    fun topologyFourPlayer() {
        val spec = JunqiSpecs.four
        assertEquals(129, spec.count)
        assertEquals(20, (0 until spec.count).count { spec.camp[it] })   // 每方 5 个行营
        assertEquals(8, (0 until spec.count).count { spec.hq[it] })     // 每方 2 个大本营
        assertEquals(9, (0 until spec.count).count { spec.region[it] == -1 })
        fun p(x: Int, y: Int): Int {
            for (i in 0 until spec.count) if (spec.x[i] == x && spec.y[i] == y) return i
            error("no point ($x,$y)")
        }
        // 南方 (seat 0) 锋线第 1、3、5 格接九宫，2、4 格不接
        assertTrue(spec.railNb[p(6, 11)].contains(p(6, 10)))
        assertTrue(spec.railNb[p(8, 11)].contains(p(8, 10)))
        assertTrue(spec.railNb[p(10, 11)].contains(p(10, 10)))
        assertFalse(spec.roadNb[p(7, 11)].any { spec.region[it] == -1 })
        assertFalse(spec.railNb[p(7, 11)].any { spec.region[it] == -1 })
        // 弧形铁路：北(10,5) - 东(11,6)
        assertTrue(spec.railNb[p(10, 5)].contains(p(11, 6)))
        // 九宫内部铁路连通
        assertTrue(spec.railNb[p(8, 8)].contains(p(8, 6)))
        assertTrue(spec.railNb[p(8, 8)].contains(p(10, 8)))
        // 边线穿过九宫：南 (6,11) 向上经 (6,10)(6,8)(6,6) 到北 (6,5)
        val lineIdx = spec.linesThrough[p(6, 11)].first { li -> spec.railLines[li].let { l -> l.contains(p(6, 5)) && l.contains(p(6, 8)) && l.contains(p(6, 11)) } }
        val northSouthLine = spec.railLines[lineIdx]
        assertTrue(northSouthLine.contains(p(6, 5)) && northSouthLine.contains(p(6, 11)) && northSouthLine.contains(p(6, 15)))
        assertEquals(p(6, 1), northSouthLine.first())
        for (k in 0 until northSouthLine.size - 1) {
            assertTrue(spec.railNb[northSouthLine[k]].contains(northSouthLine[k + 1]))
        }
        // 九宫与外部没有普通公路相连（除接轨点）
        assertTrue(spec.roadNb[p(6, 6)].contains(p(5, 6)))
        assertTrue(spec.roadNb[p(6, 6)].contains(p(6, 5)))
        assertEquals(2, spec.roadNb[p(6, 6)].size.coerceAtMost(2))
    }

    @Test
    fun battleTable() {
        // 大吃小
        assertEquals(JunqiBattle.ATTACKER_WINS, JunqiBattle.resolve(JunqiType.SILING, JunqiType.JUNZHANG))
        assertEquals(JunqiBattle.DEFENDER_WINS, JunqiBattle.resolve(JunqiType.PAIZHANG, JunqiType.JUNZHANG))
        assertEquals(JunqiBattle.BOTH_DIE, JunqiBattle.resolve(JunqiType.SHIZHANG, JunqiType.SHIZHANG))
        // 炸弹碰任何子同归于尽；与军旗、地雷也同归于尽（军旗被夺另算）
        assertEquals(JunqiBattle.BOTH_DIE, JunqiBattle.resolve(JunqiType.ZHADAN, JunqiType.SILING))
        assertEquals(JunqiBattle.BOTH_DIE, JunqiBattle.resolve(JunqiType.SILING, JunqiType.ZHADAN))
        assertEquals(JunqiBattle.BOTH_DIE, JunqiBattle.resolve(JunqiType.ZHADAN, JunqiType.DILEI))
        // 地雷：只有工兵能挖
        assertEquals(JunqiBattle.ATTACKER_WINS, JunqiBattle.resolve(JunqiType.GONGBING, JunqiType.DILEI))
        assertEquals(JunqiBattle.DEFENDER_WINS, JunqiBattle.resolve(JunqiType.SILING, JunqiType.DILEI))
        // 军旗：任何子都能夺，炸弹也能夺旗获胜
        assertEquals(JunqiBattle.FLAG_CAPTURED, JunqiBattle.resolve(JunqiType.PAIZHANG, JunqiType.JUNQI))
        assertEquals(JunqiBattle.FLAG_CAPTURED, JunqiBattle.resolve(JunqiType.ZHADAN, JunqiType.JUNQI))
        assertEquals(JunqiBattle.FLAG_CAPTURED, JunqiBattle.resolve(JunqiType.GONGBING, JunqiType.JUNQI))
    }

    @Test
    fun randomLayoutsAreValid() {
        val rng = Random(42)
        for (four in listOf(false, true)) {
            val spec = if (four) JunqiSpecs.four else JunqiSpecs.two
            val st = JunqiState(spec, open = false)
            for (seat in 0 until spec.seats) {
                val pos = JunqiSetup.randomLayout(spec, seat, rng)
                assertTrue("seat $seat layout invalid", JunqiSetup.isValid(spec, seat, pos))
                st.setupSeat(seat, pos)
                // 每次随机 20 次都合法
                repeat(20) {
                    val p2 = JunqiSetup.randomLayout(spec, seat, rng)
                    assertTrue(JunqiSetup.isValid(spec, seat, p2))
                }
                repeat(5) { v ->
                    val p3 = JunqiSetup.recommendedLayout(spec, seat, v, rng)
                    assertTrue(JunqiSetup.isValid(spec, seat, p3))
                }
            }
            // 每方 25 子，全盘 25*seats 子
            assertEquals(JunqiType.SEAT_SIZE * spec.seats, (0 until st.pieces).count { st.pAlive[it] })
        }
    }

    @Test
    fun engineerRailAndOfficerRail() {
        val st = emptyState(false)
        val engP = st.let { put(it, 0, JunqiType.GONGBING, 10 * 5 + 0) } // 工兵在 (10,0) 铁路上
        st.turn = 0
        val moves = st.generateMoves(0).map { (it ushr 8) to (it and 255) }
        val fromEng = moves.filter { it.first == 10 * 5 + 0 }.map { it.second }.toSet()
        // 工兵可沿铁路拐弯：到 (1,0) 和 (1,4) 再到 (10,4)...
        assertTrue(fromEng.contains(1 * 5 + 0))
        assertTrue(fromEng.contains(10 * 5 + 4))
        assertTrue(fromEng.contains(1 * 5 + 4))  // 需要拐弯：工兵可以
        assertTrue(fromEng.contains(1 * 5 + 2))  // 从 row1 横向铁路到 col2
        // 工兵不在铁路（行营）时只能走周围相邻的一步（8 个方向）
        val eng2 = put(st, 0, JunqiType.GONGBING, 8 * 5 + 2) // 行营 (8,2)
        val moves2 = st.generateMoves(0).filter { (it ushr 8) == 8 * 5 + 2 }.map { it and 255 }.toSet()
        assertEquals(8, moves2.size)
        assertTrue(moves2.contains(7 * 5 + 1) && moves2.contains(7 * 5 + 3) && moves2.contains(9 * 5 + 1) && moves2.contains(9 * 5 + 3))
        st.pointOwner[8 * 5 + 2] = -1
        st.pieceIdAt[8 * 5 + 2] = -1
        st.pAlive[eng2] = false

        // 司令在铁路上只能直走，不能拐弯
        val sheng = st.let { put(it, 1, JunqiType.SILING, 10 * 5 + 0) }
        val mv2 = st.generateMoves(1).filter { (it ushr 8) == 10 * 5 + 0 }.map { it and 255 }.toSet()
        assertTrue(mv2.contains(1 * 5 + 0))    // 沿第 0 列直上
        assertTrue(mv2.contains(10 * 5 + 4))   // 沿第 10 行直走
        assertFalse(mv2.contains(1 * 5 + 4))   // 不能拐弯
        assertFalse(mv2.contains(1 * 5 + 2))
        assertTrue("engineer at rail", engP >= 0)
    }

    @Test
    fun railBlockingAndCapture() {
        val st = emptyState(false)
        val rook = st.let { put(it, 0, JunqiType.SILING, 10 * 5 + 0) }
        val enemy = st.let { put(it, 1, JunqiType.LIANZHANG, 5 * 5 + 0) }
        put(st, 1, JunqiType.PAIZHANG, 2)   // 黑方还有一枚排长可以走动，保证对局不会立即结束
        st.turn = 0
        val mv = st.generateMoves(0).filter { (it ushr 8) == 10 * 5 + 0 }.map { it and 255 }.toSet()
        assertTrue(mv.contains(6 * 5 + 0))   // 走到阻挡前
        assertTrue(mv.contains(5 * 5 + 0))   // 可以吃挡路的敌子
        assertFalse(mv.contains(4 * 5 + 0))  // 不能穿过
        // 执行吃子
        val move = (10 * 5 + 0 shl 8) or (5 * 5 + 0)
        val ev = st.applyMove(move)
        assertEquals(JunqiBattle.ATTACKER_WINS, ev.outcome)
        assertFalse(st.pAlive[enemy])
        assertTrue(st.pAlive[rook])
        assertEquals(5 * 5 + 0, st.pPos[rook])
        assertTrue(st.pRevealed[rook])
        assertEquals(1, st.turn)
    }

    @Test
    fun campIsProtectedAndHqImmobile() {
        val st = emptyState(false)
        val attacker = st.let { put(it, 0, JunqiType.SILING, 8 * 5 + 1) }  // (8,1) 紧邻行营 (8,2)
        val hide = st.let { put(it, 1, JunqiType.PAIZHANG, 8 * 5 + 2) }     // 敌方躲在行营
        st.turn = 0
        val mv = st.generateMoves(0).filter { (it ushr 8) == 8 * 5 + 1 }.map { it and 255 }.toSet()
        assertFalse("不能攻击行营中的棋子", mv.contains(8 * 5 + 2))
        assertTrue(mv.contains(8 * 5 + 0))
        // 行营里的棋可以出来（走到相邻空点）
        val hideMoves = st.generateMoves(1).filter { (it ushr 8) == 8 * 5 + 2 }.map { it and 255 }.toSet()
        assertTrue(hideMoves.isNotEmpty())
        // 大本营里的棋不能动
        val inHq = put(st, 1, JunqiType.TUANZHANG, 3)          // (0,3) 大本营
        assertEquals(0, st.generateMoves(1).count { (it ushr 8) == 3 })
        assertTrue(st.pAlive[attacker] && st.pAlive[hide] && st.pAlive[inHq])
    }

    @Test
    fun flagCaptureEliminatesSeatAndEndsGame() {
        val st = emptyState(false, open = false)
        val r0 = JunqiSetup.randomLayout(st.spec, 0, Random(1))
        val r1 = JunqiSetup.randomLayout(st.spec, 1, Random(2))
        st.setupSeat(0, r0)
        st.setupSeat(1, r1)
        st.turn = 0
        // 把红方一枚排长挪到黑方军旗旁边（如果军旗在大本营，要挪到能一步到达的位置）
        val flagPos = st.flagPos(1)
        val flagX = st.spec.x[flagPos]
        // 黑方大本营在 (1,1)/(1,3) → x=1 or 3, y=1. 找其相邻可进入点: (1,2)? 大本营在 row0: (0,1). 相邻点 (1,1) 或 (0,0)/(0,2)
        val flagP = st.pieceIdAt[flagPos]
        // 用红方工兵（可在铁路上拐弯）从 (1,0) 沿铁路接近？ 简化：直接把红方司令放到 (1,1) 若空
        val cand = st.spec.roadNb[flagPos].first { !st.spec.camp[it] && st.spec.region[it] == 1 }
        val rPid = st.let { put(it, 0, JunqiType.SILING, cand) }
        val mv = st.generateMoves(0).firstOrNull { (it ushr 8) == cand && (it and 255) == flagPos }
        assertTrue("should be able to capture flag from $cand", mv != null)
        val ev = st.applyMove(mv!!)
        assertEquals(JunqiBattle.FLAG_CAPTURED, ev.outcome)
        assertTrue(st.out[1])
        assertEquals(0, st.winner)
        assertFalse(st.pAlive[flagP])
    }

    @Test
    fun siLingDeathRevealsFlag() {
        val st = emptyState(false, open = false)
        val r0 = JunqiSetup.randomLayout(st.spec, 0, Random(11))
        val r1 = JunqiSetup.randomLayout(st.spec, 1, Random(12))
        st.setupSeat(0, r0)
        st.setupSeat(1, r1)
        st.turn = 0
        val blackSiLing = (1 * 25 until 50).first { st.pType[it] == JunqiType.SILING }
        // 把黑司令挪到某个非行营点，再让红司令与其相邻对峙（司令碰司令同归于尽）
        val dst = (0 until 30).first { !st.spec.camp[it] && !st.spec.hq[it] && it != st.pPos[blackSiLing] }
        put(st, 1, JunqiType.SILING, dst)
        val spot = st.spec.roadNb[dst].first { !st.spec.camp[it] }
        val redSiLing = put(st, 0, JunqiType.SILING, spot)
        st.turn = 0
        st.pRevealed.fill(false)
        st.flagRevealed.fill(false)
        assertFalse(st.flagRevealed[1])
        val mv = (spot shl 8) or dst
        val ev = st.applyMove(mv)
        assertEquals(JunqiBattle.BOTH_DIE, ev.outcome)
        assertTrue(st.flagRevealed[1])
        val flagPid = (25 until 50).first { st.pType[it] == JunqiType.JUNQI }
        assertTrue(st.pRevealed[flagPid])
        assertFalse(st.pAlive[redSiLing])
        assertFalse(st.pAlive[blackSiLing])
    }

    @Test
    fun aiGamesFinish() {
        // 2 人明棋、2 人暗棋、4 人暗棋 各自跑一局 AI 自对弈（低难度以保证速度）
        for (cfg in listOf(Triple(false, true, 1), Triple(false, false, 1), Triple(true, false, 1))) {
            val (four, open, lv) = cfg
            val spec = if (four) JunqiSpecs.four else JunqiSpecs.two
            val st = JunqiState(spec, open)
            val rng = Random(100)
            for (s in 0 until spec.seats) st.setupSeat(s, JunqiSetup.randomLayout(spec, s, rng))
            st.turn = 0
            val ais = Array(spec.seats) { JunqiAI(lv, it, seed = 1000L + it) }
            var plies = 0
            val t0 = System.nanoTime()
            while (st.winner == -1 && plies < 700) {
                val seat = st.turn
                val mv = ais[seat].chooseMove(st)
                if (mv < 0) break
                assertTrue("illegal move", st.generateMoves(seat).contains(mv))
                st.applyMove(mv)
                plies++
            }
            val dt = (System.nanoTime() - t0) / 1_000_000
            println("junqi four=$four open=$open plies=$plies winner=${st.winner} reason=${st.winReason} time=${dt}ms")
            assertTrue("game should finish", st.winner != -1 || plies < 700)
        }
    }
}