package com.loomy.yiqu.game.aero

import kotlin.random.Random

/**
 * 飞行棋（简化经典版）：环形跑道 52 格（四色循环），每人 4 架飞机。
 * 掷 6 才能起飞；掷 6 可再掷一次（连续三次 6 则本轮作废）；落在自己颜色的格子上可再向前跳 4 格；
 * 落在对方飞机所在格把对方送回机场；跑完一圈进入自家终点跑道（6 格），必须刚好走到终点才「到家」。
 * 4 架飞机全部到家即获胜。
 */
class AeroState(val planes: IntArray, val turn: Int, val finished: IntArray)

object Aero {
    const val RING = 52
    const val FINISH = 58          // 0..51 跑道；52..57 终点跑道；58 = 到家
    const val START0 = 39          // 玩家起飞点（左侧靠下）
    const val START1 = 13          // 电脑起飞点（右侧靠上）

    fun initial(): AeroState = AeroState(IntArray(8) { -1 }, 0, IntArray(2))

    fun start(side: Int): Int = if (side == 0) START0 else START1

    /** 飞机（跑道进度 p，0..51）所在的绝对格号（0..51）。 */
    fun cell(side: Int, p: Int): Int = (start(side) + p) % RING

    fun color(cellNo: Int): Int = cellNo % 4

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
                if (color(c) == color(start(side))) {
                    // 落在自己颜色的格子上：向前跳 4 格
                    if (q + 4 <= RING - 1) q += 4
                }
            }
            p[i] = q
            // 吃子：落在对方飞机所在格，把对方送回机场
            if (q <= RING - 1) {
                val absCell = cell(side, q)
                val oppBase = (1 - side) * 4
                for (j in 0 until 4) {
                    val op = p[oppBase + j]
                    if (op in 0 until RING && cell(1 - side, op) == absCell) p[oppBase + j] = -1
                }
            }
        }
        return p
    }

    /** 返回 -1 进行中；0 玩家胜；1 电脑胜。 */
    fun result(planes: IntArray): Int {
        var c0 = 0
        var c1 = 0
        for (i in 0 until 4) if (planes[i] == FINISH) c0++
        for (i in 4 until 8) if (planes[i] == FINISH) c1++
        if (c0 == 4) return 0
        if (c1 == 4) return 1
        return -1
    }
}

class AeroAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)

    /** 为 AI（side = 1）在掷出 dice 时选择一架要走的飞机（返回 0..3）。 */
    fun choose(planes: IntArray, dice: Int): Int {
        val mm = Aero.legal(planes, 1, dice)
        if (mm.size <= 1) return if (mm.isEmpty()) -1 else mm[0]
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        var best = mm[0]
        var bestScore = -1e9
        for (k in mm) {
            val np = Aero.apply(planes, 1, k, dice)
            var sc = score(planes, np)
            val noise = when (level) { 2 -> 14.0; 3 -> 4.0; 4 -> 1.5; else -> 0.0 }
            sc += (rng.nextDouble() - 0.5) * noise
            if (sc > bestScore) { bestScore = sc; best = k }
        }
        return best
    }

    private fun score(before: IntArray, after: IntArray): Double {
        var s = 0.0
        for (k in 0 until 4) {
            val i = 4 + k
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
                for (ok in 0 until 4) {
                    val op = after[ok]
                    if (op in 0 until Aero.RING) {
                        val d = (Aero.cell(0, op) - Aero.cell(1, b) + Aero.RING) % Aero.RING
                        if (d in 1..6) s -= 1.6
                    }
                }
            }
        }
        // 被吃掉的对手（对比 before/after 的对手进度）
        for (ok in 0 until 4) {
            if (before[ok] >= 0 && after[ok] < 0) s += 26.0
        }
        return s
    }
}