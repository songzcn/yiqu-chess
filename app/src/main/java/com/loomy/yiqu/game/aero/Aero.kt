package com.loomy.yiqu.game.aero

import kotlin.random.Random

/** 机械类任务格类型（表演类惩罚不做）。 */
object AeroTask {
    const val NONE = 0
    const val ROLL = 1      // 再掷一次骰子
    const val BACK = 2      // 向后退 4 步
    const val SKIP = 3      // 罚停止掷骰一局
    const val SHIELD = 4    // 获得免死令牌
    const val ATTACK = 5    // 攻击特权：领先的敌机后退 5 步

    val NAMES = arrayOf("", "再掷一次", "后退 4 步", "罚停一局", "免死令牌", "攻击特权")
    val SHORT = arrayOf("", "再掷", "退4", "停掷", "免死", "攻击")
}

/**
 * 飞行棋（快乐游戏版）：外圈方环 52 格（14×14 沿）+ 四角基地 + 中央四色终点，4 家各 4 架飞机。
 * 座位 0 红（右上）→ 1 黄（右下）→ 2 蓝（左下）→ 3 绿（左上）顺时针轮流行棋（配色对照参考图）。
 * 经典规则：掷 6 才能起飞；掷 6 可再掷一次（连续三次 6 本轮作废）；落在本色格向前跳 4 格；
 * 落点有敌机则撞回机场（对方免死令牌可抵消）；跑完一圈进入自家终点跑道（6 格），必须刚好走到终点才「到家」。
 * 任务格（落到即触发，优先于本色跳格，任务效果全部确定性、无随机）：
 * 再掷一次 / 后退 4 步 / 罚停一局 / 获得免死令牌 / 攻击特权。
 */
object Aero {
    const val SEATS = 4
    const val RING = 52
    const val FINISH = 58          // 0..51 环道；52..57 终点跑道；58 = 到家
    const val BACK_STEPS = 4
    const val ATTACK_STEPS = 5
    const val MAX_SHIELD = 2       // 免死令牌最多同时持有 2 枚

    /** 各座位的起飞点格号：8（红·顶边右段）→ 21（黄·右边下段）→ 34（蓝·底边左段）→ 47（绿·左边上段），都是本色格。 */
    fun start(side: Int): Int = (8 + 13 * side) % RING

    /** 座位 side 的飞机（进度 p，0..51）所在的环道格号。 */
    fun cell(side: Int, p: Int): Int = (start(side) + p) % RING

    /** 环道格的四色色号（0 红 / 1 黄 / 2 蓝 / 3 绿，沿行进方向循环）。 */
    fun color(cellNo: Int): Int = cellNo % 4

    /** 座位 side 的本色色号（= 起飞点格子的颜色）。 */
    fun homeColor(side: Int): Int = color(start(side))

    /** 各家转入终点跑道的入口格（= start + 51，紧邻自家基地）。 */
    fun entry(side: Int): Int = (start(side) + RING - 1) % RING

    fun initial(): IntArray = IntArray(SEATS * 4) { -1 }

    /** 环道任务格布置（避开起飞格 / 入口格及其邻格）。 */
    val TASKS: IntArray = IntArray(RING).also { t ->
        listOf(3, 28, 42).forEach { t[it] = AeroTask.ROLL }
        listOf(5, 18, 31).forEach { t[it] = AeroTask.BACK }
        listOf(15, 40).forEach { t[it] = AeroTask.SKIP }
        listOf(16, 30, 43).forEach { t[it] = AeroTask.SHIELD }
        listOf(10, 26).forEach { t[it] = AeroTask.ATTACK }
    }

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

    /** 一次行动的完整结算（确定性，无随机）：联机两端各自推演即得到一致结果。 */
    class Outcome(
        val planes: IntArray,
        val shields: IntArray,
        val skip: IntArray,
        val events: List<Int>,      // 触发的任务类型（按触发顺序）
        val extraRoll: Boolean,     // 是否再掷一次（掷出 6 或「再掷」格）
        val capturedCount: Int,     // 撞回机场的敌机数
        val protectedCount: Int,    // 被免死令牌抵消的撞子数
        val taskCell: Int,          // 触发任务的环道格号（-1 = 无）
    )

    /** 执行座位 side 的第 k 架飞机掷 dice 点的一步，并结算撞子 / 本色跳格 / 任务格。 */
    fun resolve(
        planesIn: IntArray,
        shieldsIn: IntArray,
        skipIn: IntArray,
        side: Int,
        k: Int,
        dice: Int,
    ): Outcome {
        val p = planesIn.copyOf()
        val sh = shieldsIn.copyOf()
        val sk = skipIn.copyOf()
        val events = ArrayList<Int>()
        var extraRoll = false
        var captured = 0
        var protectedCount = 0
        var taskCell = -1
        val i = side * 4 + k

        if (p[i] < 0) {
            // 起飞：停在起飞点（起飞格无任务）
            p[i] = 0
        } else {
            var q = p[i] + dice
            if (q <= RING - 1) {
                // 注意：任务格按「绝对格号」查表，q 是进度
                val task = TASKS[cell(side, q)]
                if (task != AeroTask.NONE) {
                    // 任务格优先于本色跳格
                    taskCell = q
                    events.add(task)
                    when (task) {
                        AeroTask.ROLL -> extraRoll = true
                        AeroTask.BACK -> q = maxOf(0, q - BACK_STEPS)
                        AeroTask.SKIP -> sk[side] = 1
                        AeroTask.SHIELD -> sh[side] = minOf(MAX_SHIELD, sh[side] + 1)
                        else -> {
                            val tgt = leadingEnemy(p, side)
                            if (tgt >= 0) p[tgt] = maxOf(0, p[tgt] - ATTACK_STEPS)
                        }
                    }
                } else if (color(cell(side, q)) == homeColor(side) && q + 4 <= RING - 1) {
                    q += 4
                }
            }
            p[i] = q
            // 撞子：最终落点（环道上）有敌机 → 免死令牌抵消，否则撞回机场
            if (q <= RING - 1) {
                val abs = cell(side, q)
                for (other in 0 until SEATS) {
                    if (other == side) continue
                    for (j in 0 until 4) {
                        val oi = other * 4 + j
                        if (p[oi] in 0 until RING && cell(other, p[oi]) == abs) {
                            if (sh[other] > 0) {
                                sh[other]--
                                protectedCount++
                            } else {
                                p[oi] = -1
                                captured++
                            }
                        }
                    }
                }
            }
        }
        return Outcome(p, sh, sk, events, extraRoll, captured, protectedCount, taskCell)
    }

    /** 攻击特权的目标：环道上进度最靠前的敌机（并列取先出现的），不在终点跑道 / 机场 / 已到家。 */
    private fun leadingEnemy(p: IntArray, side: Int): Int {
        var best = -1
        var bestP = -1
        for (other in 0 until SEATS) {
            if (other == side) continue
            for (j in 0 until 4) {
                val oi = other * 4 + j
                if (p[oi] in 0 until RING && p[oi] > bestP) { bestP = p[oi]; best = oi }
            }
        }
        return best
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
    fun choose(planes: IntArray, shields: IntArray, side: Int, dice: Int): Int {
        val mm = Aero.legal(planes, side, dice)
        if (mm.size <= 1) return if (mm.isEmpty()) -1 else mm[0]
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        var best = mm[0]
        var bestScore = -1e9
        for (k in mm) {
            val out = Aero.resolve(planes, shields, IntArray(Aero.SEATS), side, k, dice)
            var sc = score(planes, out.planes, side)
            if (out.extraRoll) sc += 7.0
            if (out.capturedCount > 0) sc += 10.0 * out.capturedCount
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
                if (before[i] in 0 until Aero.RING && after[i] in 0 until Aero.RING && after[i] < before[i]) {
                    s += 0.8 * (before[i] - after[i])   // 攻击特权把敌机顶回去
                }
            }
        }
        return s
    }
}
