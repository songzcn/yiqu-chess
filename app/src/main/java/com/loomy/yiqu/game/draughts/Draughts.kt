package com.loomy.yiqu.game.draughts

import kotlin.random.Random

/** 国际跳棋（10×10）着法：from → 依次经过 hops 落点，对应吃掉 caps 上的棋子。 */
class DMove(val from: Int, val hops: IntArray, val caps: IntArray)

/**
 * 国际跳棋（国际 100 格跳棋）规则：
 * 10×10 棋盘只用深色格（r+c 为奇数），每方 20 枚棋子。兵只能斜向前走一步；吃子可向前也可向后，吃子强制且必须连续吃到底；
 * 兵到达底线升为「王」（王可任意距离飞行、隔空吃子）。吃光对方或让对方无子可动即胜。
 */
object Draughts {
    const val N = 10
    const val P = 1      // 玩家兵
    const val PK = 2     // 玩家王
    const val A = -1     // 电脑兵
    const val AK = -2    // 电脑王

    fun playable(i: Int): Boolean = ((i / 10) + (i % 10)) % 2 == 1

    fun initial(): IntArray {
        val b = IntArray(100)
        for (i in 0 until 100) {
            if (!playable(i)) continue
            val r = i / 10
            if (r <= 3) b[i] = A
            if (r >= 6) b[i] = P
        }
        return b
    }

    private fun isMine(v: Int, side: Int) = if (side == 0) v > 0 else v < 0
    private fun isOpp(v: Int, side: Int) = if (side == 0) v < 0 else v > 0

    fun moves(b: IntArray, side: Int): List<DMove> {
        val caps = ArrayList<DMove>(16)
        for (i in 0 until 100) {
            val v = b[i]
            if (v == 0 || !isMine(v, side)) continue
            val work = b.copyOf()
            val king = if (side == 0) v == PK else v == AK
            val hops = ArrayList<Int>()
            val cs = ArrayList<Int>()
            captureDfs(work, i, king, side, hops, cs, caps)
        }
        if (caps.isNotEmpty()) {
            val max = caps.maxOf { it.hops.size }
            return caps.filter { it.hops.size == max }
        }
        val out = ArrayList<DMove>(64)
        for (i in 0 until 100) {
            val v = b[i]
            if (v == 0 || !isMine(v, side)) continue
            val dirs = if ((side == 0 && v == PK) || (side == 1 && v == AK)) 4 else 2
            for (d in 0 until 4) {
                if (dirs == 2) {
                    // 兵只能向前：玩家向上（-1 行），电脑向下（+1 行）
                    val dr = if (d < 2) -1 else 1
                    if (side == 0 && dr != -1) continue
                    if (side == 1 && dr != 1) continue
                }
                val dr = if (d < 2) -1 else 1
                val dc = if (d % 2 == 0) -1 else 1
                var r = i / 10 + dr
                var c = i % 10 + dc
                while (r in 0..9 && c in 0..9) {
                    val j = r * 10 + c
                    if (b[j] != 0) break
                    out.add(DMove(i, intArrayOf(j), IntArray(0)))
                    if (!(if (side == 0) v == PK else v == AK)) break
                    r += dr; c += dc
                }
            }
        }
        return out
    }

    private fun captureDfs(
        work: IntArray, cur: Int, king: Boolean, side: Int,
        hops: MutableList<Int>, caps: MutableList<Int>, out: MutableList<DMove>,
    ) {
        var extended = false
        val r0 = cur / 10
        val c0 = cur % 10
        val piece = work[cur]
        work[cur] = 0
        for (d in 0 until 4) {
            val dr = if (d < 2) -1 else 1
            val dc = if (d % 2 == 0) -1 else 1
            var r = r0 + dr
            var c = c0 + dc
            // 先找到沿线的第一枚棋子
            while (r in 0..9 && c in 0..9 && work[r * 10 + c] == 0) {
                if (!king) break
                r += dr; c += dc
            }
            if (r !in 0..9 || c !in 0..9) continue
            val mid = r * 10 + c
            val victim = work[mid]
            if (victim == 0 || !isOpp(victim, side)) continue
            // 被吃子后面的空格（王可落在任意一格；兵只能落紧邻一格）
            var lr = r + dr
            var lc = c + dc
            var landed = false
            while (lr in 0..9 && lc in 0..9 && work[lr * 10 + lc] == 0) {
                val land = lr * 10 + lc
                landed = true
                work[mid] = 0
                hops.add(land); caps.add(mid)
                extended = true
                val promoted = king || (side == 0 && lr == 0) || (side == 1 && lr == 9)
                work[land] = if (promoted) (if (side == 0) PK else AK) else piece
                captureDfs(work, land, king, side, hops, caps, out)
                work[land] = 0
                hops.removeAt(hops.size - 1); caps.removeAt(caps.size - 1)
                work[mid] = victim
                if (!king) break   // 兵只能落在紧邻的空格
                lr += dr; lc += dc
            }
            if (!landed) continue
        }
        work[cur] = piece
        if (!extended && hops.isNotEmpty()) {
            val from = rebuildFrom(hops, caps)
            out.add(DMove(from, hops.toIntArray(), caps.toIntArray()))
        }
    }

    /** 由第一跳反推起点：中点 = (起点+落点)/2 → 起点 = 2*中 - 落点。 */
    private fun rebuildFrom(hops: List<Int>, caps: List<Int>): Int {
        val mid = caps[0] / 10 * 10 + caps[0] % 10
        val land = hops[0]
        val mr = mid / 10; val mc = mid % 10
        val lr = land / 10; val lc = land % 10
        return (2 * mr - lr) * 10 + (2 * mc - lc)
    }

    fun apply(b: IntArray, side: Int, m: DMove): IntArray {
        val nb = b.copyOf()
        val piece = nb[m.from]
        nb[m.from] = 0
        var cur = m.from
        for (i in m.hops.indices) {
            val h = m.hops[i]
            nb[h] = piece
            cur = h
            if (i < m.caps.size) nb[m.caps[i]] = 0
        }
        // 升变：士兵走到对方底线
        val row = cur / 10
        if (nb[cur] == P && row == 0) nb[cur] = PK
        if (nb[cur] == A && row == 9) nb[cur] = AK
        return nb
    }

    /** -1 进行中；0 玩家胜；1 电脑胜。 */
    fun result(b: IntArray, side: Int): Int {
        var p = 0
        var a = 0
        for (v in b) { if (v > 0) p++ else if (v < 0) a++ }
        if (p == 0) return 1
        if (a == 0) return 0
        if (moves(b, side).isEmpty()) return 1 - side
        return -1
    }
}

class DraughtsAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = Random(seed)
    private var deadline = 0L
    private var aborted = false

    fun choose(b: IntArray, side: Int): DMove? {
        val mm = Draughts.moves(b, side)
        if (mm.isEmpty()) return null
        if (level <= 1) return mm[rng.nextInt(mm.size)]
        val depth = when (level) { 2 -> 1; 3 -> 3; 4 -> 5; else -> 8 }
        val budget = when (level) { 2 -> 60; 3 -> 250; 4 -> 600; else -> 1100 }
        deadline = System.nanoTime() + budget * 1_000_000L
        aborted = false
        var order = mm
        var best = mm[0]
        var bestScore = -INF
        for (d in 1..depth) {
            var alpha = -INF
            var iterBest = -1
            var iterScore = -INF
            val scores = IntArray(order.size)
            for (i in order.indices) {
                val sc = -negamax(Draughts.apply(b, side, order[i]), 1 - side, d - 1, -INF, -alpha)
                scores[i] = sc
                if (sc > iterScore) { iterScore = sc; iterBest = i }
                if (sc > alpha) alpha = sc
                if (aborted) break
            }
            if (iterBest >= 0 && (d == 1 || !aborted)) { best = order[iterBest]; bestScore = iterScore }
            if (aborted || bestScore >= INF - 10) break
            val idx = order.indices.sortedByDescending { scores[it] }
            order = idx.map { order[it] }
        }
        return best
    }

    private fun negamax(b: IntArray, side: Int, depth: Int, alpha0: Int, beta0: Int): Int {
        if ((System.nanoTime() and 255L) == 0L && System.nanoTime() > deadline) aborted = true
        if (aborted) return 0
        val r = Draughts.result(b, side)
        if (r != -1) return if (r == side) 50000 + depth else -(50000 + depth)
        if (depth <= 0) return evalFor(b, side)
        val mm = Draughts.moves(b, side)
        var best = -INF
        var alpha = alpha0
        for (m in mm) {
            val sc = -negamax(Draughts.apply(b, side, m), 1 - side, depth - 1, -beta0, -alpha)
            if (sc > best) best = sc
            if (best > alpha) alpha = best
            if (alpha >= beta0 || aborted) break
        }
        return best
    }

    private fun evalFor(b: IntArray, side: Int): Int {
        var s = 0
        for (i in 0 until 100) {
            val v = b[i]
            if (v == 0) continue
            val r = i / 10
            val c = i % 10
            val own = v > 0
            val king = v == 2 || v == -2
            var val0 = if (king) 65 else 14 + (if (own) (9 - r) else r)
            // 边线子价值略低、底线保护
            if (c == 0 || c == 9) val0 -= 2
            s += if (own) val0 else -val0
        }
        return if (side == 0) s else -s
    }

    companion object { const val INF = 1_000_000 }
}