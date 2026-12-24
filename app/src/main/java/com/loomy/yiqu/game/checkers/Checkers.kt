package com.loomy.yiqu.game.checkers

/**
 * 跳棋（中国跳棋 / 六角跳棋）规则引擎。
 * 棋盘用立方坐标 (x, y, z)，x + y + z = 0：中央六边形半径 4（61 孔）+ 六个角各 10 孔 = 121 孔。
 * 玩家（side 0）在下方角（y 最大），目标为上方角（y 最小，即 -y 方向）。
 */
object CheckerBoard {
    const val N = 121
    const val SIZE = 17
    const val OFF = 8

    /** 六个方向（立方坐标的 (dx, dy)） */
    val DX = intArrayOf(1, 1, 0, -1, -1, 0)
    val DY = intArrayOf(-1, 0, 1, 1, 0, -1)

    val xs = IntArray(N)
    val ys = IntArray(N)
    val zs = IntArray(N)
    /** 两孔之间的六角距离（步数）。 */
    fun cubeDist(a: Int, b: Int): Int =
        (kotlin.math.abs(xs[a] - xs[b]) + kotlin.math.abs(ys[a] - ys[b]) + kotlin.math.abs(zs[a] - zs[b])) / 2
    /** (x+8)*17 + (y+8) → 孔位索引，无效为 -1 */
    val lookup = IntArray(SIZE * SIZE) { -1 }
    val nb = Array(N) { IntArray(6) { -1 } }

    /** 玩家 0 的起始角（下方 y=5..8）与目标角（上方 y=-8..-5） */
    val tipBottom = ArrayList<Int>()
    val tipTop = ArrayList<Int>()

    init {
        val seen = LinkedHashMap<Pair<Int, Int>, Triple<Int, Int, Int>>()
        // 中央六边形
        for (x in -4..4) for (y in -4..4) {
            val z = -x - y
            if (z in -4..4) seen.putIfAbsent(x to y, Triple(x, y, z))
        }
        // 六个角
        fun addTip(kind: Int) {
            for (yy in 5..8) for (xx in -4..(4 - yy)) {
                val zz = -xx - yy
                val t = when (kind) {
                    0 -> Triple(xx, yy, zz)
                    1 -> Triple(yy, zz, xx)
                    2 -> Triple(zz, xx, yy)
                    3 -> Triple(-xx, -yy, -zz)
                    4 -> Triple(-yy, -zz, -xx)
                    else -> Triple(-zz, -xx, -yy)
                }
                seen.putIfAbsent(t.first to t.second, t)
            }
        }
        for (k in 0..5) addTip(k)

        require(seen.size == N) { "checkers board should have 121 holes, got ${seen.size}" }
        var i = 0
        for ((_, t) in seen) {
            xs[i] = t.first
            ys[i] = t.second
            zs[i] = t.third
            lookup[(t.first + OFF) * SIZE + (t.second + OFF)] = i
            i++
        }
        for (p in 0 until N) {
            for (d in 0..5) {
                val nx = xs[p] + DX[d]
                val ny = ys[p] + DY[d]
                if (nx + OFF in 0 until SIZE && ny + OFF in 0 until SIZE) {
                    nb[p][d] = lookup[(nx + OFF) * SIZE + (ny + OFF)]
                }
            }
        }
        for (p in 0 until N) {
            if (ys[p] >= 5 && ys[p] <= 8 && xs[p] <= -(ys[p] - 4)) tipBottom.add(p)
            if (ys[p] <= -5 && ys[p] >= -8 && xs[p] >= (-ys[p] - 4)) tipTop.add(p)
        }
    }

    private fun abs(v: Int) = if (v < 0) -v else v

    fun idx(x: Int, y: Int): Int {
        if (x + OFF !in 0 until SIZE || y + OFF !in 0 until SIZE) return -1
        return lookup[(x + OFF) * SIZE + (y + OFF)]
    }

    /** 立方坐标距离（六角距离）。 */
    fun hexDist(x1: Int, y1: Int, x2: Int, y2: Int): Int {
        val dx = x1 - x2
        val dy = y1 - y2
        val dz = -dx - dy
        return maxOf(abs(dx), abs(dy), abs(dz))
    }

    /** 从 from 出发的所有可达落点：相邻空位一步，以及任意次连续跳跃（BFS）。 */
    fun destinations(cells: IntArray, from: Int): IntArray {
        val res = ArrayList<Int>(16)
        val visited = BooleanArray(N)
        visited[from] = true
        // 单步
        for (d in 0..5) {
            val q = nb[from][d]
            if (q >= 0 && cells[q] == 0) res.add(q)
        }
        // 连跳 BFS
        val queue = IntArray(N)
        var qh = 0
        var qt = 0
        queue[qt++] = from
        while (qh < qt) {
            val cur = queue[qh++]
            for (d in 0..5) {
                val mid = nb[cur][d]
                if (mid < 0 || cells[mid] == 0) continue
                val dst = nb[mid][d]
                if (dst < 0 || cells[dst] != 0 || visited[dst]) continue
                visited[dst] = true
                res.add(dst)
                queue[qt++] = dst
            }
        }
        return res.toIntArray()
    }

    /** 生成 side 的全部着法，编码 (from shl 8) or to；out 至少 800 个位置。 */
    fun genMoves(cells: IntArray, side: Int, out: IntArray): Int {
        val me = side + 1
        var n = 0
        for (from in 0 until N) {
            if (cells[from] != me) continue
            val ds = destinations(cells, from)
            for (to in ds) {
                out[n++] = (from shl 8) or to
            }
        }
        return n
    }

    fun isWin(cells: IntArray, side: Int): Boolean {
        val me = side + 1
        val goal = if (side == 0) tipTop else tipBottom
        for (g in goal) if (cells[g] != me) return false
        return true
    }

    /** side 的棋子全部进入了目标角（只在目标角里判断，AI 评估用）。 */
    fun goalProgress(cells: IntArray, side: Int): Int {
        val me = side + 1
        val goal = if (side == 0) tipTop else tipBottom
        var c = 0
        for (g in goal) if (cells[g] == me) c++
        return c
    }
}

/** 一局跳棋（2 人对战：玩家执红位于下方，电脑执蓝位于上方）。 */
class CheckerPosition(empty: Boolean = false) {
    /** 0 空；1 = 玩家（side 0）；2 = 电脑（side 1） */
    val cells = IntArray(CheckerBoard.N).also {
        if (!empty) {
            for (p in CheckerBoard.tipBottom) it[p] = 1
            for (p in CheckerBoard.tipTop) it[p] = 2
        }
    }
    var side = 0
    var winner = -1
    var winReason = ""
    var moveNumber = 0

    fun clone(): CheckerPosition {
        val p = CheckerPosition(true)
        cells.copyInto(p.cells)
        p.side = side
        p.winner = winner
        p.winReason = winReason
        p.moveNumber = moveNumber
        return p
    }

    fun key(): Long {
        var h = 1125899906842597L + side
        for (i in 0 until CheckerBoard.N) h = h * 31 + cells[i]
        return h
    }

    /** 执行一步（from → to，可以是连跳的最终落点）；不做合法性检查。返回是否终局。 */
    fun applyMove(mv: Int): Boolean {
        val from = mv ushr 8
        val to = mv and 255
        val mover = side
        cells[from] = 0
        cells[to] = mover + 1
        moveNumber++
        if (CheckerBoard.isWin(cells, mover)) {
            winner = mover
            winReason = "全部棋子到达对面角"
            return true
        }
        side = 1 - mover
        // 对方是否完全无路可走（理论上不会发生，兜底）
        val buf = IntArray(800)
        if (CheckerBoard.genMoves(cells, side, buf) == 0) {
            winner = mover
            winReason = "对方无子可动"
            return true
        }
        return false
    }
}

/** 跳棋电脑棋手。等级 1..5：入门、初级、中级、高级、大师。 */
class CheckerAI(val level: Int, seed: Long = System.nanoTime()) {
    private val rng = kotlin.random.Random(seed)
    private var work: CheckerPosition? = null
    private val moveBufs = Array(16) { IntArray(800) }
    private var nodes = 0
    private var deadlineNs = 0L
    private var aborted = false

    private val maxDepth: Int
    private val beam: Int
    private val noise: Int
    private val topK: Int
    private val randomChance: Double
    private val timeMs: Long

    init {
        when (level) {
            1 -> { maxDepth = 1; beam = 80; noise = 22; topK = 4; randomChance = 0.2; timeMs = 200 }
            2 -> { maxDepth = 1; beam = 80; noise = 8; topK = 2; randomChance = 0.04; timeMs = 250 }
            3 -> { maxDepth = 2; beam = 48; noise = 2; topK = 1; randomChance = 0.0; timeMs = 400 }
            4 -> { maxDepth = 3; beam = 36; noise = 0; topK = 1; randomChance = 0.0; timeMs = 800 }
            else -> { maxDepth = 4; beam = 24; noise = 0; topK = 1; randomChance = 0.0; timeMs = 1600 }
        }
    }

    private fun timeUp(): Boolean {
        if (aborted) return true
        if ((nodes and 127) == 0 && System.nanoTime() > deadlineNs) aborted = true
        return aborted
    }

    private val goalDist0 = IntArray(CheckerBoard.N)  // 到上方角的最近距离（玩家 0 的目标）
    private val goalDist1 = IntArray(CheckerBoard.N)

    init {
        for (p in 0 until CheckerBoard.N) {
            var d0 = 99
            var d1 = 99
            for (g in CheckerBoard.tipTop) {
                val d = CheckerBoard.hexDist(CheckerBoard.xs[p], CheckerBoard.ys[p], CheckerBoard.xs[g], CheckerBoard.ys[g])
                if (d < d0) d0 = d
            }
            for (g in CheckerBoard.tipBottom) {
                val d = CheckerBoard.hexDist(CheckerBoard.xs[p], CheckerBoard.ys[p], CheckerBoard.xs[g], CheckerBoard.ys[g])
                if (d < d1) d1 = d
            }
            goalDist0[p] = d0
            goalDist1[p] = d1
        }
    }

    /** 从 side 视角的静态评分（越大越有利）。 */
    private fun evaluate(p: CheckerPosition): Int {
        var s = 0
        val cells = p.cells
        for (i in 0 until CheckerBoard.N) {
            val v = cells[i]
            if (v == 0) continue
            val d = if (v == 1) goalDist0[i] else goalDist1[i]
            // 距离目标角越近越好；已进入目标角的棋子额外加分
            val base = (17 - d) * 10
            val inGoal = if (v == 1) (d == 0) else (d == 0)
            val bonus = if (inGoal) 45 else 0
            if (v == 1) s += base + bonus else s -= base + bonus
        }
        return if (p.side == 0) s else -s
    }

    private fun negamax(depth: Int, alphaIn: Int, betaIn: Int, ply: Int): Int {
        val p = work!!
        nodes++
        if (timeUp()) return 0
        if (depth <= 0) return evaluate(p)
        val moves = moveBufs[ply]
        val n = CheckerBoard.genMoves(p.cells, p.side, moves)
        if (n == 0) return -50000 + ply
        // 着法排序：按走完后的静态评分（快速）
        val side = p.side
        val scores = IntArray(n)
        for (i in 0 until n) {
            val mv = moves[i]
            val from = mv ushr 8
            val to = mv and 255
            // 快速增益：到目标的距离变化
            val dFrom = if (side == 0) goalDist0[from] else goalDist1[from]
            val dTo = if (side == 0) goalDist0[to] else goalDist1[to]
            scores[i] = (dFrom - dTo) * 10
        }
        for (i in 1 until n) {
            val mv = moves[i]; val sc = scores[i]; var j = i - 1
            while (j >= 0 && scores[j] < sc) { moves[j + 1] = moves[j]; scores[j + 1] = scores[j]; j-- }
            moves[j + 1] = mv; scores[j + 1] = sc
        }
        val limit = if (ply == 0) n else minOf(n, beam)
        var alpha = alphaIn
        var best = -1000000
        for (i in 0 until limit) {
            val mv = moves[i]
            val from = mv ushr 8
            val to = mv and 255
            val moved = p.cells[from]
            p.cells[from] = 0
            p.cells[to] = moved
            var sc: Int
            if (CheckerBoard.isWin(p.cells, side)) {
                sc = 50000 - ply - 1
            } else {
                p.side = 1 - side
                sc = -negamax(depth - 1, -betaIn, -alpha, ply + 1)
                p.side = side
            }
            p.cells[from] = moved
            p.cells[to] = 0
            if (aborted) return 0
            if (sc > best) best = sc
            if (sc > alpha) alpha = sc
            if (alpha >= betaIn) break
        }
        return best
    }

    /** 为当前局面（p.side 行棋）选择一步。 */
    fun chooseMove(input: CheckerPosition): Int {
        val p = input.clone()
        work = p
        nodes = 0
        aborted = false
        deadlineNs = System.nanoTime() + timeMs * 1_000_000L
        val moves = IntArray(800)
        val n = CheckerBoard.genMoves(p.cells, p.side, moves)
        if (n == 0) return -1
        if (randomChance > 0 && rng.nextDouble() < randomChance) return moves[rng.nextInt(n)]

        // 先按一步评估打分，取前 beam 个候选
        val side = p.side
        val quick = IntArray(n)
        for (i in 0 until n) {
            val mv = moves[i]
            val from = mv ushr 8
            val to = mv and 255
            val dFrom = if (side == 0) goalDist0[from] else goalDist1[from]
            val dTo = if (side == 0) goalDist0[to] else goalDist1[to]
            quick[i] = (dFrom - dTo) * 12 + (if (side == 0 && to in CheckerBoard.tipTop) 30 else 0)
        }
        val order = (0 until n).sortedByDescending { quick[it] }
        val candidates = order.take(minOf(beam, n)).map { moves[it] }.toMutableList()

        if (maxDepth <= 1) {
            val noiseAmp = noise
            val scored = candidates.map { mv ->
                val from = mv ushr 8
                val to = mv and 255
                val moved = p.cells[from]
                p.cells[from] = 0
                p.cells[to] = moved
                val win = CheckerBoard.isWin(p.cells, side)
                p.side = 1 - side
                var sc = if (win) 50000 else -evaluate(p)
                p.side = side
                p.cells[from] = moved
                p.cells[to] = 0
                sc += (rng.nextDouble() * 2 - 1).toInt() * noiseAmp
                mv to sc
            }.sortedByDescending { it.second }
            val top = scored[0].second
            val pool = scored.take(minOf(topK, scored.size)).filter { it.second >= top - maxOf(noiseAmp * 2, 1) }
            return pool[rng.nextInt(pool.size)].first
        }

        // 迭代加深
        var bestMove = candidates[0]
        for (d in 1..maxDepth) {
            var alpha = -1000000
            var iterBest = -1
            var iterBestScore = -1000000
            val iterScores = IntArray(candidates.size) { -1000000 }
            for ((i, mv) in candidates.withIndex()) {
                val from = mv ushr 8
                val to = mv and 255
                val moved = p.cells[from]
                p.cells[from] = 0
                p.cells[to] = moved
                var sc: Int
                if (CheckerBoard.isWin(p.cells, side)) {
                    sc = 50000
                } else {
                    p.side = 1 - side
                    sc = -negamax(d - 1, -1000000, -alpha, 1)
                    p.side = side
                }
                p.cells[from] = moved
                p.cells[to] = 0
                if (aborted) break
                iterScores[i] = sc
                if (sc > iterBestScore) {
                    iterBestScore = sc
                    iterBest = mv
                    if (sc > alpha) alpha = sc
                }
            }
            if (aborted) break
            bestMove = iterBest
            val idx = candidates.indices.sortedByDescending { iterScores[it] }
            val newCands = idx.map { candidates[it] }
            for (i in newCands.indices) candidates[i] = newCands[i]
            if (iterBestScore >= 49000) break
        }
        return bestMove
    }
}