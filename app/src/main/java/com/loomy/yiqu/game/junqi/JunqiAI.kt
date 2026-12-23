package com.loomy.yiqu.game.junqi

import kotlin.math.abs
import kotlin.random.Random

/**
 * 军棋电脑棋手（2 人陆战棋 / 4 人四国军棋，明棋与暗棋通用）。
 * 暗棋模式下只使用“己方棋子 + 已公开棋子”的信息，对未知敌子用概率分布估计期望收益，
 * 不会偷看暗子身份；再结合危险度（下一步可能被谁吃）、护旗、行营与推进等位置因素打分。
 * 等级 1..5：入门、初级、中级、高级、大师。
 */
class JunqiAI(val difficulty: Int, val perspective: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private val noiseAmp: Double
    private val topPick: Int
    private val randomChance: Double

    init {
        when (difficulty) {
            1 -> { noiseAmp = 9.0; topPick = 4; randomChance = 0.22 }
            2 -> { noiseAmp = 4.5; topPick = 2; randomChance = 0.04 }
            3 -> { noiseAmp = 1.5; topPick = 1; randomChance = 0.0 }
            4 -> { noiseAmp = 0.5; topPick = 1; randomChance = 0.0 }
            else -> { noiseAmp = 0.1; topPick = 1; randomChance = 0.0 }
        }
    }

    private inner class Ctx(val state: JunqiState) {
        val enemySeats = ArrayList<Int>()
        val attackersAt: Array<ArrayList<Int>> = Array(state.n) { ArrayList() }
        val unknownCounts = HashMap<Int, IntArray>()
        val myFlagPos: Int
        val dist: IntArray
        val guard: BooleanArray
        val enemyFlagKnown: Int

        init {
            for (s in 0 until state.seats) {
                if (!state.out[s] && !state.isAlly(s, perspective)) enemySeats.add(s)
            }
            for (s in enemySeats) {
                val mv = state.generateMoves(s)
                for (m in mv) {
                    val from = m ushr 8
                    val to = m and 255
                    val pid = state.pieceIdAt[from]
                    if (pid >= 0) attackersAt[to].add(pid)
                }
            }
            for (s in 0 until state.seats) {
                if (s == perspective || state.out[s]) continue
                val counts = IntArray(JunqiType.COUNT)
                for (t in 0 until JunqiType.COUNT) counts[t] = JunqiType.COUNTS[t]
                for (k in 0 until JunqiType.SEAT_SIZE) {
                    val pid = s * JunqiType.SEAT_SIZE + k
                    if (state.pRevealed[pid]) counts[state.pType[pid]]--
                }
                unknownCounts[s] = counts
            }
            myFlagPos = state.flagPos(perspective)
            // 敌军大本营 / 已亮明的军旗位置（推进目标）
            val targets = ArrayList<Int>()
            var known = -1
            for (s in enemySeats) {
                val fp = state.flagPos(s)
                if (fp >= 0 && state.isVisibleTo(perspective, state.pieceIdAt[fp])) {
                    targets.add(fp)
                    if (known < 0) known = fp
                } else {
                    for (p in 0 until state.n) if (state.spec.region[p] == s && state.spec.hq[p]) targets.add(p)
                }
            }
            enemyFlagKnown = known
            val spec = state.spec
            dist = IntArray(state.n)
            for (p in 0 until state.n) {
                var best = 999
                for (t in targets) {
                    val d = abs(spec.x[p] - spec.x[t]) + abs(spec.y[p] - spec.y[t])
                    if (d < best) best = d
                }
                dist[p] = best
            }
            guard = BooleanArray(state.n)
            if (myFlagPos >= 0) {
                val fx = spec.x[myFlagPos]
                val fy = spec.y[myFlagPos]
                for (p in 0 until state.n) {
                    if (spec.region[p] != perspective) continue
                    if (abs(spec.x[p] - fx) + abs(spec.y[p] - fy) == 1) guard[p] = true
                }
            }
        }
    }

    private fun allowed(state: JunqiState, type: Int, pos: Int, moved: Boolean): Boolean {
        val spec = state.spec
        return when (type) {
            JunqiType.JUNQI -> spec.hq[pos] && !moved
            JunqiType.DILEI -> spec.lr[pos] >= 4 && !moved
            JunqiType.ZHADAN -> !(spec.lr[pos] == 0 && !moved)
            else -> true
        }
    }

    /** 未知敌子在当前位置的类型概率分布（仅依据公开信息：剩余子数、位置限制、是否移动过）。 */
    private fun belief(state: JunqiState, ctx: Ctx, pid: Int): DoubleArray {
        val owner = state.pOwner[pid]
        val counts = ctx.unknownCounts[owner] ?: IntArray(JunqiType.COUNT)
        val pos = state.pPos[pid]
        val moved = state.pMoved[pid]
        val arr = DoubleArray(JunqiType.COUNT)
        var sum = 0.0
        for (t in 0 until JunqiType.COUNT) {
            if (counts[t] <= 0) continue
            if (!allowed(state, t, pos, moved)) continue
            arr[t] = counts[t].toDouble()
            sum += counts[t]
        }
        if (sum > 0.0) {
            for (t in 0 until JunqiType.COUNT) arr[t] /= sum
        } else {
            // 兜底：不做位置约束
            var s2 = 0.0
            for (t in 0 until JunqiType.COUNT) {
                if (counts[t] > 0) {
                    arr[t] = counts[t].toDouble()
                    s2 += counts[t]
                }
            }
            if (s2 > 0) for (t in 0 until JunqiType.COUNT) arr[t] /= s2
        }
        return arr
    }

    private fun immediateValue(aType: Int, dType: Int, outcome: Int): Double {
        return when (outcome) {
            JunqiBattle.FLAG_CAPTURED -> 100000.0
            JunqiBattle.ATTACKER_WINS -> JunqiType.VALUE[dType]
            JunqiBattle.DEFENDER_WINS -> -JunqiType.VALUE[aType]
            else -> JunqiType.VALUE[dType] - JunqiType.VALUE[aType]
        }
    }

    private fun scoreMove(state: JunqiState, mv: Int, ctx: Ctx): Double {
        val from = mv ushr 8
        val to = mv and 255
        val pid = state.pieceIdAt[from]
        val type = state.pType[pid]
        val defPid = state.pieceIdAt[to]
        var score = 0.0
        var killsDefender = false
        var winsGame = false

        if (defPid >= 0) {
            if (state.isVisibleTo(perspective, defPid)) {
                val dType = state.pType[defPid]
                val oc = JunqiBattle.resolve(type, dType)
                score += immediateValue(type, dType, oc)
                if (oc == JunqiBattle.FLAG_CAPTURED) {
                    winsGame = true
                } else if (oc == JunqiBattle.ATTACKER_WINS) {
                    killsDefender = true
                }
            } else {
                val b = belief(state, ctx, defPid)
                var ev = 0.0
                for (t in 0 until JunqiType.COUNT) {
                    if (b[t] > 0.0) ev += b[t] * immediateValue(type, t, JunqiBattle.resolve(type, t))
                }
                score += ev
            }
        }

        if (winsGame) return 1e9

        // 落点被敌方下一步吃掉的风险
        var risk = 0.0
        for (e in ctx.attackersAt[to]) {
            if (e == defPid) continue
            if (!state.pAlive[e]) continue
            val loss: Double = if (state.isVisibleTo(perspective, e)) {
                val eType = state.pType[e]
                immediateValue(eType, type, JunqiBattle.resolve(eType, type))
            } else {
                val b = belief(state, ctx, e)
                var v = 0.0
                for (t in 0 until JunqiType.COUNT) {
                    if (b[t] > 0.0) v += b[t] * immediateValue(t, type, JunqiBattle.resolve(t, type))
                }
                v
            }
            if (loss > risk) risk = loss
        }
        if (risk > 0.0) score -= risk * 0.85

        // 军旗告急：走后仍有敌子能一步夺旗，重罚
        val flagPos = ctx.myFlagPos
        if (flagPos >= 0) {
            var threatened = false
            for (e in ctx.attackersAt[flagPos]) {
                if (!state.pAlive[e]) continue
                if (e == defPid && killsDefender) continue
                if (state.isAlly(state.pOwner[e], perspective)) continue
                threatened = true
                break
            }
            if (threatened) score -= if (state.spec.four) 2600.0 else 4200.0
        }

        // 位置因素
        val spec = state.spec
        if (spec.camp[to] && defPid < 0) score += 2.2
        if (spec.camp[from]) score -= 0.8
        score += (ctx.dist[from] - ctx.dist[to]) * 0.35
        if (spec.rail[to] && !spec.rail[from]) score += 0.25
        if (ctx.guard[from] && !ctx.guard[to]) score -= 0.6
        // 让大子尽量不躲在大本营（进去就出不来）——本来就不能出，这里只处理“把大子送进大本营”
        if (spec.hq[to] && JunqiType.isOfficer(type) && type != JunqiType.GONGBING) {
            if (JunqiType.RANK[type] >= 5) score -= 2.5
        }
        // 工兵优先靠近敌方后两排（挖雷/探旗）
        if (type == JunqiType.GONGBING && ctx.dist[to] <= 3) score += 1.2
        return score
    }

    /** 选择一步棋，返回编码着法；无棋可走返回 -1。 */
    fun chooseMove(state: JunqiState): Int {
        val moves = state.generateMoves(perspective)
        if (moves.isEmpty()) return -1
        if (randomChance > 0.0 && rng.nextDouble() < randomChance) {
            return moves[rng.nextInt(moves.size)]
        }
        val ctx = Ctx(state)
        val scored = ArrayList<Pair<Int, Double>>(moves.size)
        for (mv in moves) {
            val noise = if (noiseAmp > 0.0) (rng.nextDouble() * 2.0 - 1.0) * noiseAmp else 0.0
            scored.add(mv to (scoreMove(state, mv, ctx) + noise))
        }
        scored.sortByDescending { it.second }
        if (topPick <= 1) return scored[0].first
        val pool = scored.take(minOf(topPick, scored.size))
        // 只在与第一名差距不大的候选中挑
        val topScore = pool[0].second
        val filtered = pool.filter { it.second >= topScore - if (difficulty == 1) 6.0 else 1.5 }
        return filtered[rng.nextInt(filtered.size)].first
    }
}