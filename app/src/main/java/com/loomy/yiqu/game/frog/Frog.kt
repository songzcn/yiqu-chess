package com.loomy.yiqu.game.frog

import kotlin.random.Random

/**
 * 双人跳棋（换位跳 / 青蛙跳）：一条直线上 7 个格，双方各 3 子分列两端，隔一枚棋子跳越或前进一步，
 * 先把三枚棋子全部换到对面一端者胜（不能后退）。
 */
object FrogRules {
    const val N = 7

    fun initial(): IntArray = intArrayOf(1, 1, 1, 0, 2, 2, 2)

    /** side: 0 = 玩家（1，向右走），1 = 电脑（2，向左走）。返回 (from shl 4) or to 的列表。 */
    fun moves(b: IntArray, side: Int): IntArray {
        val me = side + 1
        val dir = if (side == 0) 1 else -1
        val out = IntArray(12)
        var n = 0
        for (i in 0 until N) {
            if (b[i] != me) continue
            val s1 = i + dir
            if (s1 in 0 until N && b[s1] == 0) out[n++] = (i shl 4) or s1
            val s2 = i + 2 * dir
            if (s2 in 0 until N && b[s1] != 0 && b[s2] == 0) out[n++] = (i shl 4) or s2
        }
        return out.copyOf(n)
    }

    fun apply(b: IntArray, mv: Int): IntArray {
        val nb = b.copyOf()
        val from = mv ushr 4
        val to = mv and 15
        nb[to] = nb[from]
        nb[from] = 0
        return nb
    }

    /** -1 进行中；0 玩家胜；1 电脑胜。 */
    fun result(b: IntArray, turn: Int): Int {
        var pRight = 0   // 玩家棋子已经到了最右 3 格
        var aLeft = 0    // 电脑棋子已经到了最左 3 格
        for (i in 4 until 7) if (b[i] == 1) pRight++
        for (i in 0 until 3) if (b[i] == 2) aLeft++
        if (pRight == 3) return 0
        if (aLeft == 3) return 1
        if (moves(b, turn).isEmpty()) return 1 - turn
        return -1
    }
}

class FrogAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private val memo = HashMap<Long, Int>()

    private fun key(b: IntArray, turn: Int, depth: Int): Long {
        var k = turn.toLong()
        for (i in 0 until 7) k = k * 4 + b[i]
        return k * 32 + depth
    }

    fun chooseMove(b: IntArray, side: Int): Int {
        val mm = FrogRules.moves(b, side)
        if (mm.isEmpty()) return -1
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        val depth = when (level) { 2 -> 2; 3 -> 4; 4 -> 8; else -> 24 }
        memo.clear()
        var best = mm[0]
        var bestScore = -9999
        for (m in mm) {
            val sc = -search(FrogRules.apply(b, m), 1 - side, depth - 1)
            if (sc > bestScore) { bestScore = sc; best = m }
        }
        return best
    }

    private fun search(b: IntArray, turn: Int, depth: Int): Int {
        val r = FrogRules.result(b, turn)
        if (r != -1) return if (r == turn) 900 + depth else -(900 + depth)
        if (depth <= 0) return eval(b, turn)
        val k = key(b, turn, depth)
        memo[k]?.let { return it }
        val mm = FrogRules.moves(b, turn)
        var best = -9999
        for (m in mm) {
            val sc = -search(FrogRules.apply(b, m), 1 - turn, depth - 1)
            if (sc > best) best = sc
            if (best >= 900) break
        }
        memo[k] = best
        return best
    }

    /** 评估（turn 视角）：推进了多少子、离目标还有多远。 */
    private fun eval(b: IntArray, turn: Int): Int {
        var s = 0
        for (i in 0 until 7) {
            when (b[i]) {
                1 -> s += i            // 玩家越靠右越好
                2 -> s -= i
            }
        }
        return if (turn == 0) s else -s
    }
}