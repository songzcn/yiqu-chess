package com.loomy.yiqu.game.aero

import kotlin.random.Random

/**
 * 飞行棋（经典四人版）：环形跑道 52 格（四色循环），4 家各 4 架飞机。
 * 座位 0（红，左下角）→ 1（绿，左上角）→ 2（蓝，右上角）→ 3（黄，右下角）按顺时针轮流行棋。
 * 掷 6 才能起飞；掷 6 可再掷一次（连续三次 6 则本轮作废）；落在自己颜色的格子上可再向前跳 4 格；
 * 落在其他飞机所在格把对方送回机场；跑完一圈进入自家终点跑道（6 格），必须刚好走到终点才「到家」。
 * 4 架飞机全部到家即获胜。
 */
class AeroState(val planes: IntArray, val turn: Int, val finished: IntArray)

object Aero {
    const val SEATS = 4
    const val RING = 52
    const val FINISH = 58          // 0..51 跑道；52..57 终点跑道；58 = 到家

    /** 各座位的起飞点格号：39（左下角）→ 0（左上角）→ 13（右上角）→ 26（右下角）。 */
    fun start(side: Int): Int = (39 + 13 * side) % RING

    /** 座位 side 的飞机（跑道进度 p，0..51）所在的绝对格号（0..51）。 */
    fun cell(side: Int, p: Int): Int = (start(side) + p) % RING

    fun color(cellNo: Int): Int = cellNo % 4

    /** 座位 side 的本色色号（= 起飞点格子的颜色）。 */
    fun homeColor(side: Int): Int = color(start(side))

    fun initial(): AeroState = AeroState(IntArray(SEATS * 4) { -1 }, 0, IntArray(SEATS))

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

    fun apply(planesIn: IntArray, side: Int, k: Int, dice: Int): IntArray {
        val p = planesIn.copyOf()
        val base = side * 4
        val i = base + k
        if (p[i] < 0) {
            p[i] = 0
        } else {
            var q = p[i] + dice
            if (q <= RING - 1) {
                val c = cell(side, q)
                if (color(c) == homeColor(side)) {
                    // 落在自己颜色的格子上：向前跳 4 格
                    if (q + 4 <= RING - 1) q += 4
                }
            }
            p[i] = q
            // 吃子：落在其他座位飞机所在格，把它们送回机场
            if (q <= RING - 1) {
                val absCell = cell(side, q)
                for (other in 0 until SEATS) {
                    if (other == side) continue
                    val ob = other * 4
                    for (j in 0 until 4) {
                        val op = p[ob + j]
                        if (op in 0 until RING && cell(other, op) == absCell) p[ob + j] = -1
                    }
                }
            }
        }
        return p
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
            val np = Aero.apply(planes, side, k, dice)
            var sc = score(planes, np, side)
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
            // 飞行中的飞机被对手逼近时略扣分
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
        // 被你吃掉的对手（对比 before/after 的对手进度）
        for (oth in 0 until Aero.SEATS) {
            if (oth == side) continue
            for (ok in 0 until 4) {
                val i = oth * 4 + ok
                if (before[i] >= 0 && after[i] < 0) s += 26.0
            }
        }
        return s
    }
}