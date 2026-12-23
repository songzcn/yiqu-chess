package com.loomy.yiqu.game.gomoku

import kotlin.random.Random

/** 五子棋规则：15×15 棋盘，无禁手（自由规则），横、竖、斜任意方向连成 5 子（含 5 子以上）即胜。 */
object GomokuRules {
    const val SIZE = 15
    const val N = 225

    val DX = intArrayOf(1, 0, 1, 1)
    val DY = intArrayOf(0, 1, 1, -1)

    fun initialBoard(): IntArray = IntArray(N)

    /** 若 idx 处落子后形成 5 连（或以上），返回 true；只检查经过 idx 的线路。 */
    fun isWinAt(board: IntArray, idx: Int): Boolean {
        val color = board[idx]
        if (color == 0) return false
        val r = idx / SIZE
        val c = idx % SIZE
        for (d in 0..3) {
            var count = 1
            var k = 1
            while (true) {
                val nr = r + DY[d] * k
                val nc = c + DX[d] * k
                if (nr !in 0 until SIZE || nc !in 0 until SIZE || board[nr * SIZE + nc] != color) break
                count++
                k++
            }
            k = 1
            while (true) {
                val nr = r - DY[d] * k
                val nc = c - DX[d] * k
                if (nr !in 0 until SIZE || nc !in 0 until SIZE || board[nr * SIZE + nc] != color) break
                count++
                k++
            }
            if (count >= 5) return true
        }
        return false
    }

    /** 返回经过 idx 的成五连线（用于高亮）；未成五返回 null。 */
    fun winLine(board: IntArray, idx: Int): IntArray? {
        val color = board[idx]
        if (color == 0) return null
        val r = idx / SIZE
        val c = idx % SIZE
        for (d in 0..3) {
            val cells = ArrayList<Int>()
            cells.add(idx)
            var k = 1
            while (true) {
                val nr = r + DY[d] * k
                val nc = c + DX[d] * k
                if (nr !in 0 until SIZE || nc !in 0 until SIZE || board[nr * SIZE + nc] != color) break
                cells.add(nr * SIZE + nc)
                k++
            }
            k = 1
            while (true) {
                val nr = r - DY[d] * k
                val nc = c - DX[d] * k
                if (nr !in 0 until SIZE || nc !in 0 until SIZE || board[nr * SIZE + nc] != color) break
                cells.add(nr * SIZE + nc)
                k++
            }
            if (cells.size >= 5) return cells.toIntArray()
        }
        return null
    }

    fun hasAnyStone(board: IntArray): Boolean {
        for (i in 0 until N) if (board[i] != 0) return true
        return false
    }

    /** 距离最近已有棋子不超过 2 的空点集合（候选点）。 */
    fun candidatePoints(board: IntArray, radius: Int = 2): IntArray {
        if (!hasAnyStone(board)) return intArrayOf((SIZE / 2) * SIZE + SIZE / 2)
        val mark = BooleanArray(N)
        val out = ArrayList<Int>()
        for (i in 0 until N) {
            if (board[i] == 0) continue
            val r = i / SIZE
            val c = i % SIZE
            for (dr in -radius..radius) for (dc in -radius..radius) {
                val nr = r + dr
                val nc = c + dc
                if (nr !in 0 until SIZE || nc !in 0 until SIZE) continue
                val j = nr * SIZE + nc
                if (board[j] == 0 && !mark[j]) {
                    mark[j] = true
                    out.add(j)
                }
            }
        }
        return out.toIntArray()
    }
}

/**
 * 五子棋电脑棋手（执白后手）。
 * 评估方法：对每个候选点，用「5 格窗口」法分别计算己方落子后的进攻分与对方若在此落子的威胁分，
 * 攻守相加；中高难度再对候选做一层“对手最佳应手”的校验。
 */
class GomokuAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)

    private val noise: Int
    private val topPick: Int
    private val randomChance: Double
    private val twoPlyK: Int
    private val timeMs: Long

    init {
        when (level) {
            1 -> { noise = 700; topPick = 4; randomChance = 0.25; twoPlyK = 0; timeMs = 300 }
            2 -> { noise = 250; topPick = 2; randomChance = 0.05; twoPlyK = 0; timeMs = 400 }
            3 -> { noise = 60; topPick = 1; randomChance = 0.0; twoPlyK = 6; timeMs = 700 }
            4 -> { noise = 0; topPick = 1; randomChance = 0.0; twoPlyK = 10; timeMs = 1100 }
            else -> { noise = 0; topPick = 1; randomChance = 0.0; twoPlyK = 16; timeMs = 2000 }
        }
    }

    private var nodes = 0
    private var deadlineNs = 0L
    private var aborted = false

    private fun timeUp(): Boolean {
        if (aborted) return true
        if ((nodes and 255) == 0 && System.nanoTime() > deadlineNs) aborted = true
        return aborted
    }

    private val WINDOW_WEIGHT = intArrayOf(0, 1, 10, 80, 1000, 1_000_000)

    /**
     * 假设 color 在 idx 落子后，经过 idx 的 4 条线上所有「5 格窗口」的得分之和。
     * 若窗口内没有对方棋子，则按该窗口中己方棋子数量计分（5 子即胜）。
     */
    private fun pointScore(board: IntArray, idx: Int, color: Int): Int {
        val opp = 3 - color
        val r = idx / GomokuRules.SIZE
        val c = idx % GomokuRules.SIZE
        var total = 0
        for (d in 0..3) {
            val dx = GomokuRules.DX[d]
            val dy = GomokuRules.DY[d]
            // 5 个包含 idx 的窗口：起点沿反方向偏移 -4..0 步
            for (start in -4..0) {
                var mine = 0
                var blocked = false
                for (k in 0 until 5) {
                    val off = start + k
                    val nr = r + dy * off
                    val nc = c + dx * off
                    if (nr !in 0 until GomokuRules.SIZE || nc !in 0 until GomokuRules.SIZE) continue
                    val v = if (off == 0) color else board[nr * GomokuRules.SIZE + nc]
                    if (v == opp) {
                        blocked = true
                        break
                    }
                    if (v == color) mine++
                }
                if (!blocked) total += WINDOW_WEIGHT[mine]
            }
        }
        return total
    }

    private class Cand(val idx: Int, var score: Int)

    private fun scoreAll(board: IntArray, color: Int, cands: IntArray): ArrayList<Cand> {
        val opp = 3 - color
        val list = ArrayList<Cand>(cands.size)
        for (idx in cands) {
            if (board[idx] != 0) continue
            val atk = pointScore(board, idx, color)
            val def = pointScore(board, idx, opp)
            list.add(Cand(idx, atk + (def * 0.85).toInt() + centerBonus(idx)))
        }
        return list
    }

    private fun centerBonus(idx: Int): Int {
        val r = idx / GomokuRules.SIZE
        val c = idx % GomokuRules.SIZE
        val d = Math.abs(r - 7) + Math.abs(c - 7)
        return ((14 - d).coerceAtLeast(0)) * 2
    }

    /** 为 color 选择落点；board 中 color 的棋子数应等于对方或对方少一（即轮 color 走）。 */
    fun chooseMove(board: IntArray, color: Int): Int {
        deadlineNs = System.nanoTime() + timeMs * 1_000_000L
        aborted = false
        nodes = 0
        val cands = GomokuRules.candidatePoints(board, 2)
        val scored = scoreAll(board, color, cands)
        if (scored.isEmpty()) return -1

        // 直接成五 / 必须挡对方成五
        var bestWin = -1
        var bestWinScore = 0
        for (c in scored) {
            if (c.score > bestWinScore) {
                bestWinScore = c.score
                bestWin = c.idx
            }
        }
        // 若能直接五连，落子
        for (c in scored) {
            if (pointScore(board, c.idx, color) >= 1_000_000) return c.idx
        }

        val adjusted = ArrayList<Cand>(scored.size)
        for (c in scored) {
            val noiseVal = if (noise > 0) rng.nextInt(-noise, noise + 1) else 0
            adjusted.add(Cand(c.idx, c.score + noiseVal))
        }
        adjusted.sortByDescending { it.score }

        if (twoPlyK == 0) {
            if (randomChance > 0 && rng.nextDouble() < randomChance) return adjusted[rng.nextInt(adjusted.size)].idx
            val pool = adjusted.take(topPick)
            val top = pool[0].score
            val filtered = pool.filter { it.score >= top - maxOf(noise, 1) }
            return filtered[rng.nextInt(filtered.size)].idx
        }

        // 两层校验：我的落子 → 对手最佳应手
        val opp = 3 - color
        val sim = board.copyOf()
        val shortlist = adjusted.take(minOf(twoPlyK + 2, adjusted.size))
        var best = -1
        var bestTotal = Int.MIN_VALUE
        for (c in shortlist) {
            if (aborted) break
            sim[c.idx] = color
            val myScore = c.score
            var winNow = false
            // 我这一手是否直接成五
            if (GomokuRules.isWinAt(sim, c.idx)) winNow = true
            var oppBest = 0
            if (!winNow) {
                val oppCands = GomokuRules.candidatePoints(sim, 1)
                val oppScored = scoreAll(sim, opp, oppCands)
                oppScored.sortByDescending { it.score }
                oppBest = oppScored.firstOrNull()?.score ?: 0
            }
            sim[c.idx] = 0
            val total = if (winNow) Int.MAX_VALUE / 2 else myScore - (oppBest * 0.95).toInt()
            if (total > bestTotal) {
                bestTotal = total
                best = c.idx
            }
        }
        return if (best >= 0) best else adjusted[0].idx
    }
}