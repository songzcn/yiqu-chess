package com.loomy.yiqu.game.backgammon

import kotlin.random.Random

/** 印度双陆棋（双陆 / Backgammon）：24 个棋位，双方各 15 子。点数 > 0 为玩家棋子，< 0 为电脑棋子。 */
class BgState(val pts: IntArray, var barP: Int, var barA: Int, var offP: Int, var offA: Int) {
    fun copy(): BgState = BgState(pts.copyOf(), barP, barA, offP, offA)
}

object Backgammon {
    const val BAR = 24
    const val OFF = -1
    const val ILL = -2

    fun initial(): BgState {
        val pts = IntArray(24)
        // 玩家（白）：24 点 2 子、13 点 5 子、8 点 3 子、6 点 5 子
        pts[23] = 2; pts[12] = 5; pts[7] = 3; pts[5] = 5
        // 电脑（黑）：1 点 2 子、12 点 5 子、17 点 3 子、19 点 5 子
        pts[0] = -2; pts[11] = -5; pts[16] = -3; pts[18] = -5
        return BgState(pts, 0, 0, 0, 0)
    }

    /** 玩家方向：index 递减；电脑：递增。from = BAR 表示从板点（bar）入场。 */
    private fun dir(side: Int) = if (side == 0) -1 else 1

    private fun own(v: Int, side: Int) = if (side == 0) v > 0 else v < 0
    private fun opp(v: Int, side: Int) = if (side == 0) v < 0 else v > 0

    /** 该方是否全部进入自家内盘（可以开始移离）。 */
    fun canBearOff(s: BgState, side: Int): Boolean {
        if (side == 0) {
            if (s.barP > 0) return false
            for (i in 6..23) if (s.pts[i] > 0) return false
            return true
        }
        if (s.barA > 0) return false
        for (i in 0..17) if (s.pts[i] < 0) return false
        return true
    }

    /** 计算 from（0..23，或 BAR）用某一颗骰子能走到哪里；返回目标 index、OFF（移离）或 ILL（不合法）。 */
    fun targetFor(s: BgState, side: Int, from: Int, die: Int): Int {
        if (from == BAR) {
            val bar = if (side == 0) s.barP else s.barA
            if (bar <= 0) return ILL
            val to = if (side == 0) 24 - die else die - 1
            if (to !in 0..23) return ILL
            if (opp(s.pts[to], side) && (if (side == 0) s.pts[to] <= -2 else s.pts[to] >= 2)) return ILL
            return to
        }
        val v = s.pts[from]
        if (!own(v, side)) return ILL
        val to = from + dir(side) * die
        if (to in 0..23) {
            val t = s.pts[to]
            if (opp(t, side) && (if (side == 0) t <= -2 else t >= 2)) return ILL
            return to
        }
        // 移离（bear off）
        if (!canBearOff(s, side)) return ILL
        return if (side == 0) {
            if (from == die - 1) OFF
            else if (from < die - 1 && (from + 1..5).all { s.pts[it] <= 0 }) OFF
            else ILL
        } else {
            val need = 24 - die
            if (from == need) OFF
            else if (from > need && (need + 1 until from).all { s.pts[it] >= 0 }) OFF   // 高于 needed 的内盘后方无子
            else ILL
        }
    }

    fun applyMove(s: BgState, side: Int, from: Int, die: Int): BgState {
        val to = targetFor(s, side, from, die)
        if (to == ILL) return s
        val n = s.copy()
        if (from == BAR) {
            if (side == 0) n.barP-- else n.barA--
        } else {
            n.pts[from] -= if (side == 0) 1 else -1
        }
        if (to == OFF) {
            if (side == 0) n.offP++ else n.offA++
            return n
        }
        // 击中对方孤子
        if (side == 0 && n.pts[to] == -1) { n.pts[to] = 0; n.barA++ }
        if (side == 1 && n.pts[to] == 1) { n.pts[to] = 0; n.barP++ }
        n.pts[to] += if (side == 0) 1 else -1
        return n
    }

    /** 一枚骰子下所有可走的 (from, to) 组合。 */
    fun singleMoves(s: BgState, side: Int, die: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        val bar = if (side == 0) s.barP else s.barA
        if (bar > 0) {
            val t = targetFor(s, side, BAR, die)
            if (t != ILL) out.add(BAR to t)
            return out
        }
        for (i in 0..23) {
            if (!own(s.pts[i], side)) continue
            val t = targetFor(s, side, i, die)
            if (t != ILL) out.add(i to t)
        }
        return out
    }

    /** 用剩下的骰子能把局面推到哪些终局（AI 与提示用），返回去重后的状态列表。 */
    fun sequences(s: BgState, side: Int, dice: List<Int>): List<BgState> {
        val out = LinkedHashMap<String, BgState>()
        fun rec(cur: BgState, left: MutableList<Int>) {
            var moved = false
            for (idx in left.indices) {
                val d = left[idx]
                val ms = singleMoves(cur, side, d)
                if (ms.isEmpty()) continue
                moved = true
                left.removeAt(idx)
                for ((f, _) in ms) {
                    val nxt = applyMove(cur, side, f, d)
                    val before = out.size
                    rec(nxt, left)
                    if (out.size == before && left.isEmpty()) out[key(nxt)] = nxt
                }
                left.add(idx, d)
            }
            if (!moved) out[key(cur)] = cur
        }
        rec(s, dice.toMutableList())
        return out.values.toList()
    }

    private fun key(s: BgState): String = s.pts.joinToString(",") + "|" + s.barP + "|" + s.barA + "|" + s.offP + "|" + s.offA

    /** 返回 -1 进行中；0 玩家胜；1 电脑胜。 */
    fun result(s: BgState): Int {
        if (s.offP >= 15) return 0
        if (s.offA >= 15) return 1
        return -1
    }
}

class BackgammonAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)

    /** 电脑掷出 dice 后，选择最有利的走法序列。 */
    fun choose(s: BgState, dice: List<Int>): BgState {
        val seqs = Backgammon.sequences(s, 1, dice)
        if (seqs.isEmpty()) return s
        if (level <= 1) return seqs[rng.nextInt(seqs.size)]
        var best = seqs[0]
        var bestScore = -1e9
        val noise = when (level) { 2 -> 6.0; 3 -> 2.5; 4 -> 0.8; else -> 0.0 }
        for (st in seqs) {
            var sc = evalFor(st, 1)
            sc += (rng.nextDouble() - 0.5) * noise
            if (sc > bestScore) { bestScore = sc; best = st }
        }
        return best
    }

    /** 从 side 视角的局面评估。 */
    fun evalFor(s: BgState, side: Int): Double {
        var v = 0.0
        // 移离的子越多越好
        v += (s.offA - s.offP) * 22.0
        // 棋子越靠近自家内盘越好：电脑在 index 大处好；玩家在 index 小处好
        for (i in 0..23) {
            val c = s.pts[i]
            if (c < 0) v += -c * (i * 0.6 + 6.0)      // 电脑棋子：越靠右越好
            else if (c > 0) v -= c * ((23 - i) * 0.6 + 6.0) // 玩家棋子：越靠左越好
        }
        v -= s.barA * 16.0        // 电脑被关在板点很糟
        v += s.barP * 16.0
        // 孤子（被击中风险）
        for (i in 0..23) {
            if (s.pts[i] == -1 && i <= 17) v -= 6.0    // 电脑的孤子可能被玩家击中
            if (s.pts[i] == 1 && i >= 6) v += 5.0      // 玩家的孤子可能被击中（对电脑有利）
        }
        // 自家内盘的完整封锁（连续 6 点都有 2 子以上）
        var block = 0
        for (i in 18..23) if (s.pts[i] <= -2) block++
        v += block * 5.0
        return if (side == 1) v else -v
    }
}