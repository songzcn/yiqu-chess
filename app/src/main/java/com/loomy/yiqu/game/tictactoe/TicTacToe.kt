package com.loomy.yiqu.game.tictactoe

import kotlin.random.Random

/** 井字棋规则：3×3，1 = X（玩家先手），2 = O（电脑）。 */
object TttRules {
    val LINES = arrayOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
    )

    /** 0 = 未结束；1 = X 胜；2 = O 胜；3 = 平局。 */
    fun status(b: IntArray): Int {
        for (l in LINES) {
            val v = b[l[0]]
            if (v != 0 && v == b[l[1]] && v == b[l[2]]) return v
        }
        for (v in b) if (v == 0) return 0
        return 3
    }

    /** 取胜的连线（用于高亮）；无人获胜返回 null。 */
    fun winLine(b: IntArray): IntArray? {
        for (l in LINES) {
            val v = b[l[0]]
            if (v != 0 && v == b[l[1]] && v == b[l[2]]) return l
        }
        return null
    }
}

/**
 * 井字棋电脑：完美 minimax（必不败）。等级 1..5 通过“随机失误概率”区分：
 * 入门 75%、初级 45%、中级 15%、高级 4%、大师 0%（完美）。
 */
class TttAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private val mistakeRate: Double = when (level) {
        1 -> 0.75
        2 -> 0.45
        3 -> 0.15
        4 -> 0.04
        else -> 0.0
    }

    fun chooseMove(input: IntArray, me: Int): Int {
        val board = input.copyOf()
        val empties = ArrayList<Int>()
        for (i in 0..8) if (board[i] == 0) empties.add(i)
        if (empties.isEmpty()) return -1
        if (mistakeRate > 0 && rng.nextDouble() < mistakeRate) return empties[rng.nextInt(empties.size)]
        // 完美着法：所有并列最优里随机选一个
        val best = ArrayList<Int>()
        var bestScore = Int.MIN_VALUE
        for (i in empties) {
            board[i] = me
            val sc = search(board, 3 - me, me, 1)
            board[i] = 0
            if (sc > bestScore) {
                bestScore = sc
                best.clear()
                best.add(i)
            } else if (sc == bestScore) {
                best.add(i)
            }
        }
        return best[rng.nextInt(best.size)]
    }

    /** 返回 me 视角的分数：胜 = 10 - depth，负 = depth - 10，平 = 0。 */
    private fun search(board: IntArray, turn: Int, me: Int, depth: Int): Int {
        val st = TttRules.status(board)
        if (st == 3) return 0
        if (st != 0) return if (st == me) 10 - depth else depth - 10
        var best = if (turn == me) Int.MIN_VALUE else Int.MAX_VALUE
        for (i in 0..8) {
            if (board[i] != 0) continue
            board[i] = turn
            val sc = search(board, 3 - turn, me, depth + 1)
            board[i] = 0
            if (turn == me) {
                if (sc > best) best = sc
            } else {
                if (sc < best) best = sc
            }
        }
        return best
    }
}
