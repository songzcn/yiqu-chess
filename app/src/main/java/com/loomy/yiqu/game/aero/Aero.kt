package com.loomy.yiqu.game.aero

import kotlin.random.Random

/**
 * 飞行棋（经典标准棋盘）：17×17 标准盘 —— 四角 4×4 基地、四条本色终点跑道直插中央、
 * 中央 3×3 四色风车星（各家终点圈）、环道 52 格顺时针一圈。
 * 座位 0 红（左上）→ 1 黄（右上）→ 2 蓝（右下）→ 3 绿（左下）顺时针轮流行棋。
 * 经典规则：掷 6 才能起飞；掷 6 可再掷一次（连续三个 6 本轮作废）；落在本色格向前跳 4 格；
 * 落点有敌机则撞回机场；跑完一圈（52 格）从自家跑道口转入 6 格终点跑道，必须刚好走到才「到家」。
 * 4 架飞机全部到家即获胜。
 */
object Aero {
    const val SEATS = 4
    const val RING = 52
    const val FINISH = 58          // 0..51 环道；52..57 终点跑道；58 = 到家

    /** 各座位起飞点（环道格号）：红 40 · 黄 1 · 蓝 14 · 绿 27（= 自家跑道口 + 1，都是本色格）。 */
    private val STARTS = intArrayOf(40, 1, 14, 27)

    fun start(side: Int): Int = STARTS[side]

    /** 座位 side 的飞机（进度 p，0..51）所在的环道格号。 */
    fun cell(side: Int, p: Int): Int = (start(side) + p) % RING

    /** 环道格的色号（0 红 / 1 黄 / 2 蓝 / 3 绿，沿行进方向循环）。 */
    fun color(cellNo: Int): Int = cellNo % 4

    /** 座位 side 的本色色号（= 起飞点格子的颜色）。 */
    fun homeColor(side: Int): Int = color(start(side))

    /** 各家转入终点跑道的跑道口（= start + 51）：红 39 · 黄 0 · 蓝 13 · 绿 26。 */
    fun entry(side: Int): Int = (start(side) + RING - 1) % RING

    fun initial(): IntArray = IntArray(SEATS * 4) { -1 }

    fun legal(planes: IntArray, side: Int, dice: Int): IntArray {
        val base = side * 4
        val out = IntArray(4)
        var n = 0
        for (k in 0 until 4) {
            val p = planes[base + k]
            if (p == FINISH) continue
            if (p < 0) {
                if (dice == 6) out[n++] = k
            } else if (p + dice <= FINISH) {
                out[n++] = k
            }
        }
        return out.copyOf(n)
    }

    class Outcome(val planes: IntArray, val capturedCount: Int, val jumped: Boolean)

    /** 经典结算（确定性，无随机）：起飞 / 前进 / 本色跳 4 / 撞子。 */
    fun resolve(planesIn: IntArray, side: Int, k: Int, dice: Int): Outcome {
        val p = planesIn.copyOf()
        var captured = 0
        var jumped = false
        val i = side * 4 + k
        if (p[i] < 0) {
            p[i] = 0   // 掷 6 起飞，停到起飞点
        } else {
            var q = p[i] + dice
            if (q <= RING - 1) {
                if (color(cell(side, q)) == homeColor(side) && q + 4 <= RING - 1) {
                    q += 4
                    jumped = true
                }
            }
            p[i] = q
            if (q <= RING - 1) {
                val abs = cell(side, q)
                for (other in 0 until SEATS) {
                    if (other == side) continue
                    for (j in 0 until 4) {
                        val oi = other * 4 + j
                        if (p[oi] in 0 until RING && cell(other, p[oi]) == abs) {
                            p[oi] = -1
                            captured++
                        }
                    }
                }
            }
        }
        return Outcome(p, captured, jumped)
    }

    /** 返回 -1 进行中；否则为获胜座位 0..3。 */
    fun result(planes: IntArray): Int {
        for (s in 0 until SEATS) {
            var c = 0
            for (k in 0 until 4) if (planes[s * 4 + k] == FINISH) c++
            if (c == 4) return s
        }
        return -1
    }
}

class AeroAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)

    /** 为座位 side 在掷出 dice 时选择一架要走的飞机（返回 0..3；无棋可走返回 -1）。 */
    fun choose(planes: IntArray, side: Int, dice: Int): Int {
        val mm = Aero.legal(planes, side, dice)
        if (mm.size <= 1) return if (mm.isEmpty()) -1 else mm[0]
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        var best = mm[0]
        var bestScore = -1e9
        for (k in mm) {
            val out = Aero.resolve(planes, side, k, dice)
            var sc = score(planes, out.planes, side)
            if (out.jumped) sc += 3.0
            val noise = when (level) { 2 -> 14.0; 3 -> 4.0; 4 -> 1.5; else -> 0.0 }
            sc += (rng.nextDouble() - 0.5) * noise
            if (sc > bestScore) { bestScore = sc; best = k }
        }
        return best
    }

    private fun score(before: IntArray, after: IntArray, side: Int): Double {
        var s = 0.0
        val base = side * 4
        for (k in 0 until 4) {
            val i = base + k
            val a = before[i]
            val b = after[i]
            s += when {
                b == Aero.FINISH -> 120.0
                b >= 0 && a >= 0 -> 1.0 * (b - a)
                a < 0 && b == 0 -> 22.0
                else -> 0.0
            }
            if (b in 0 until Aero.RING) {
                for (oth in 0 until Aero.SEATS) {
                    if (oth == side) continue
                    for (ok in 0 until 4) {
                        val op = after[oth * 4 + ok]
                        if (op in 0 until Aero.RING) {
                            val d = (Aero.cell(oth, op) - Aero.cell(side, b) + Aero.RING) % Aero.RING
                            if (d in 1..6) s -= 1.6
                        }
                    }
                }
            }
        }
        for (oth in 0 until Aero.SEATS) {
            if (oth == side) continue
            for (ok in 0 until 4) {
                val i = oth * 4 + ok
                if (before[i] in 0 until Aero.RING && after[i] < 0) s += 26.0
            }
        }
        return s
    }
}