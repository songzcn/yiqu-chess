package com.loomy.yiqu.game.go

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * 围棋电脑棋手：启发式评估（提子、救子、打吃、禁入己眼）+ 影响力围地估算，
 * 中高难度再做一层“对手最佳应手”的两层校验。
 * 等级 1..5：入门、初级、中级、高级、大师。
 */
class GoAI(val geo: GoGeometry, val level: Int, seed: Long = System.nanoTime()) {
    private val size = geo.size
    private val n = geo.n
    private val R: Int = when {
        size <= 9 -> 3
        size <= 13 -> 4
        else -> 5
    }
    private val T: Double = R.toDouble()

    private val noiseAmp: Double
    private val topPick: Int
    private val randomChance: Double
    private val twoPlyK: Int
    private val timeMs: Long

    init {
        when (level) {
            1 -> { noiseAmp = 8.0; topPick = 5; randomChance = 0.30; twoPlyK = 0; timeMs = 300 }
            2 -> { noiseAmp = 3.0; topPick = 3; randomChance = 0.04; twoPlyK = 0; timeMs = 450 }
            3 -> { noiseAmp = 1.2; topPick = 2; randomChance = 0.0; twoPlyK = 6; timeMs = 800 }
            4 -> { noiseAmp = 0.45; topPick = 1; randomChance = 0.0; twoPlyK = 10; timeMs = 1400 }
            else -> { noiseAmp = 0.0; topPick = 1; randomChance = 0.0; twoPlyK = 14; timeMs = 2400 }
        }
    }

    private val rng = Random(seed)
    private var deadlineNs = 0L
    private var timedOut = false

    private class Scored(val idx: Int, val score: Double) {
        var total: Double = score
    }

    private fun now() = System.nanoTime()

    // ------------------------------------------------------------ 影响力与地域

    private fun areaAt(cells: ByteArray, p: Int): Double {
        val v = cells[p].toInt()
        if (v == 1) return 1.0
        if (v == 2) return -1.0
        val inf = geo.influenceAt(cells, p, R)
        return (inf / T).coerceIn(-1.0, 1.0)
    }

    /** 着一子（含提子）对局部“地盘”评估的影响（正值对我方有利）。 */
    private fun areaDelta(before: ByteArray, after: ByteArray, idx: Int, capturedPos: IntArray, sign: Double): Double {
        var delta = 0.0
        val r0 = idx / size
        val c0 = idx % size
        // 以落点为中心
        for (dr in -R..R) {
            val rr = r0 + dr
            if (rr < 0 || rr >= size) continue
            val rem = R - (if (dr < 0) -dr else dr)
            val cc0 = max(0, c0 - rem)
            val cc1 = min(size - 1, c0 + rem)
            for (cc in cc0..cc1) {
                val p = rr * size + cc
                val d = areaAt(after, p) - areaAt(before, p)
                if (d != 0.0) delta += d
            }
        }
        // 被提棋子周围
        for (cap in capturedPos) {
            val rr0 = cap / size
            val cc0 = cap % size
            for (dr in -R..R) {
                val rr = rr0 + dr
                if (rr < 0 || rr >= size) continue
                val rem = R - (if (dr < 0) -dr else dr)
                val c1 = max(0, cc0 - rem)
                val c2 = min(size - 1, cc0 + rem)
                for (cc in c1..c2) {
                    val p = rr * size + cc
                    // 避开已统计的落点窗口
                    if (kotlin.math.abs(rr - r0) + kotlin.math.abs(cc - c0) <= R) continue
                    val d = areaAt(after, p) - areaAt(before, p)
                    if (d != 0.0) delta += d
                }
            }
        }
        return delta * sign
    }

    // ------------------------------------------------------------ 单点评估

    /** 返回 idx 落子的启发式得分；不合法返回 null。 */
    private fun evaluate(pos: GoPosition, idx: Int, color: Int, moveNumber: Int, withArea: Boolean): Double? {
        val before = pos.cells
        if (before[idx].toInt() != 0) return null
        if (idx == pos.ko) return null
        val opp = 3 - color
        val sign = if (color == 1) 1.0 else -1.0
        val after = before.copyOf()
        val out = GoRules.tryPlay(after, geo, idx, color, pos.ko)
        if (!out.ok) return null

        val captured = out.captured
        var score = 0.0
        if (captured > 0) {
            score += 12.0 * captured + 4.0
            if (captured >= 3) score += 4.0
        }

        // 自紧一气（送吃）惩罚
        if (captured == 0 && out.ownLibs == 1) {
            score -= 20.0 + 2.0 * out.ownSize
        }

        // 救出被打吃的己方棋组
        var savedBonus = 0.0
        var atariBonus = 0.0
        val handled = BooleanArray(n)
        val stoneBuf = IntArray(n)
        for (q in geo.nb[idx]) {
            val bq = before[q].toInt()
            if (bq == color) {
                if (handled[q]) continue
                val gi = GoRules.groupInfo(before, geo, q, stoneBuf)
                for (k in 0 until gi.size) handled[stoneBuf[k]] = true
                if (gi.liberties == 1 && out.ownLibs >= 2) {
                    savedBonus += 6.0 + 1.5 * gi.size
                }
            } else if (bq == opp && after[q].toInt() == opp) {
                if (handled[q]) continue
                val gi = GoRules.groupInfo(after, geo, q, stoneBuf)
                for (k in 0 until gi.size) handled[stoneBuf[k]] = true
                if (gi.liberties == 1 && out.ownLibs >= 2) {
                    atariBonus += min(6.0, 2.5 + 0.7 * gi.size)
                }
            }
        }
        score += savedBonus + atariBonus

        // 填自己的眼
        if (captured == 0 && savedBonus == 0.0) {
            var allMine = true
            for (q in geo.nb[idx]) {
                if (before[q].toInt() != color) {
                    allMine = false
                    break
                }
            }
            if (allMine) score -= 14.0
        }

        if (withArea) {
            score += 0.9 * areaDelta(before, after, idx, out.capturedPositions, sign)
        }

        // 布局偏好
        val r = idx / size
        val c = idx % size
        val line = minOf(r, size - 1 - r, c, size - 1 - c)
        if (moveNumber < size * 2) {
            if (line == 0) score -= 5.0
            else if (line == 1) score -= 1.5
            else if (line == 2 || line == 3) score += 1.0
        }
        if (moveNumber < 8 && geo.starPoints.contains(idx)) score += 2.2

        // 已有牢固势力范围内落子（收官阶段填地）通常无益
        if (captured == 0 && savedBonus == 0.0 && atariBonus == 0.0 && moveNumber > 12) {
            val own = sign * geo.influenceAt(before, idx, R)
            if (own > 2.0 * T) score -= 6.0
        }
        return score
    }

    /** 某方在当前局面下所有候选点的评估（不含噪声、不含两层校验）。 */
    private fun allScores(pos: GoPosition, color: Int, moveNumber: Int, withArea: Boolean, allowTimeout: Boolean): ArrayList<Scored> {
        val list = ArrayList<Scored>(64)
        for (i in 0 until n) {
            if (allowTimeout && (i and 63) == 0 && now() > deadlineNs) {
                timedOut = true
                break
            }
            if (pos.cells[i].toInt() != 0) continue
            val s = evaluate(pos, i, color, moveNumber, withArea)
            if (s != null) list.add(Scored(i, s))
        }
        return list
    }

    /** 对手最佳应手的分值（便宜评估：不含地域增量）。 */
    private fun bestReplyScore(posAfter: GoPosition, opp: Int, moveNumber: Int): Double {
        var best = 0.0
        val cells = posAfter.cells
        for (i in 0 until n) {
            if (cells[i].toInt() != 0) continue
            if (i == posAfter.ko) continue
            val s = evaluate(posAfter, i, opp, moveNumber, withArea = false)
            if (s != null && s > best) best = s
        }
        return best
    }

    /**
     * 选择一手棋。返回落点 index，或 -1 表示停一手（Pass）。
     * 调用前 pos.toMove 应为 color。
     */
    fun chooseMove(pos: GoPosition, color: Int): Int {
        deadlineNs = now() + timeMs * 1_000_000L
        timedOut = false
        val moveNumber = pos.moveNumber
        val scored = allScores(pos, color, moveNumber, withArea = true, allowTimeout = true)
        if (scored.isEmpty()) return -1

        // 加噪声
        val adjusted = ArrayList<Scored>(scored.size)
        for (s in scored) {
            val noise = if (noiseAmp > 0.0) (rng.nextDouble() * 2.0 - 1.0) * noiseAmp else 0.0
            adjusted.add(Scored(s.idx, s.score + noise))
        }

        // 低难度：直接在前几名中挑选
        if (twoPlyK == 0) {
            adjusted.sortByDescending { it.score }
            if (randomChance > 0 && rng.nextDouble() < randomChance) {
                return adjusted[rng.nextInt(adjusted.size)].idx
            }
            val pool = adjusted.take(min(topPick, adjusted.size))
            if (pool.size == 1) return if (pool[0].score < passThreshold(moveNumber)) -1 else pool[0].idx
            // 只保留与第一名差距不大的
            val top = pool[0].score
            val filtered = pool.filter { it.score >= top - 1.5 }
            val pick = filtered[rng.nextInt(filtered.size)]
            return if (pick.score < passThreshold(moveNumber)) -1 else pick.idx
        }

        // 中高难度：两层校验
        adjusted.sortByDescending { it.score }
        val shortlist = adjusted.take(min(twoPlyK + 2, adjusted.size)).toMutableList()
        for (c in shortlist) {
            val sim = pos.copy()
            sim.toMove = color
            val res = sim.play(c.idx)
            if (res < 0) {
                c.total = -1e9
                continue
            }
            val oppBest = bestReplyScore(sim, 3 - color, moveNumber + 1)
            c.total = c.score - 0.7 * max(oppBest, 0.0)
        }
        shortlist.sortByDescending { it.total }
        val best = shortlist[0]
        if (best.total < passThreshold(moveNumber)) return -1
        if (level == 3 && shortlist.size >= 2 && shortlist[1].total >= best.total - 0.3 && rng.nextDouble() < 0.25) {
            return shortlist[1].idx
        }
        return best.idx
    }

    private fun passThreshold(moveNumber: Int): Double {
        return if (moveNumber < size * 3) -1e9 else -3.0
    }
}