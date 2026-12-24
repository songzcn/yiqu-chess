package com.loomy.yiqu.game.folk

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 民间「点线棋」通用引擎。
 * 覆盖：三子棋（三子成三）、跳井游戏（憋死牛 / 裤裆棋）、牛角棋、斜方棋、奥雀雀棋（Alquerque）、西瓜棋。
 * 棋盘统一表示为一组「棋位」+ 相邻关系（边）；棋子用 1（玩家，side 0）和 2（电脑，side 1）。
 */
enum class FolkKind { LINE3, BLOCKADE, HORN, ALQUERQUE, MELON }

class FolkSpec(
    val id: String,
    val name: String,
    val en: String,
    val kind: FolkKind,
    val xs: FloatArray,
    val ys: FloatArray,
    val adj: Array<IntArray>,
    val lines: List<IntArray> = emptyList(),
    val init0: IntArray = IntArray(0),
    val init1: IntArray = IntArray(0),
    /** 牛角棋：黑子抵达这些点即获胜（底部底线）。 */
    val goal1: IntArray = IntArray(0),
    /** 牛角棋：每个棋位所在的层（0 = 牛角尖，6 = 底部）。 */
    val levelOf: IntArray = IntArray(0),
) {
    val n: Int get() = xs.size
}

/** 一个完整着法：from = -1 表示布局落子；steps 依次经过的落点；caps 对应每一步被吃的棋位（-1 表示没有）。 */
class FolkMove(val from: Int, val to: Int, val steps: IntArray, val caps: IntArray)

class FolkState(val b: IntArray, val turn: Int, val p0: Int = 0, val p1: Int = 0, val ply: Int = 0)

class FolkGame(val spec: FolkSpec) {
    val n = spec.n

    companion object {
        const val MATE = 100000
        const val INF = 1_000_000
    }

    // ---------------------------------------------------------------- 初始局面
    fun initial(): FolkState {
        val b = IntArray(n)
        if (spec.kind == FolkKind.LINE3) return FolkState(b, 0)
        for (p in spec.init0) b[p] = 1
        for (p in spec.init1) b[p] = 2
        val first = if (spec.kind == FolkKind.HORN) 1 else 0 // 牛角棋：黑子（电脑）先走
        return FolkState(b, first)
    }

    // ---------------------------------------------------------------- 着法生成
    fun moves(s: FolkState): List<FolkMove> {
        return when (spec.kind) {
            FolkKind.LINE3 -> line3Moves(s)
            FolkKind.BLOCKADE -> {
                val mm = slideMoves(s) { _, _ -> true }
                // 跳井 / 斜方棋的礼让规则：开局第一步不能把对方一步憋死
                if (s.ply == 0) mm.filter { m -> moves(apply(s, m)).isNotEmpty() } else mm
            }
            FolkKind.HORN -> slideMoves(s) { from, to -> if (s.turn == 0) spec.levelOf[to] <= spec.levelOf[from] else true }
            FolkKind.ALQUERQUE -> alquerqueMoves(s)
            FolkKind.MELON -> melonMoves(s)
        }
    }

    private inline fun slideMoves(s: FolkState, allow: (Int, Int) -> Boolean): List<FolkMove> {
        val out = ArrayList<FolkMove>(24)
        val me = s.turn + 1
        for (p in 0 until n) {
            if (s.b[p] != me) continue
            for (q in spec.adj[p]) {
                if (s.b[q] == 0 && allow(p, q)) out.add(FolkMove(p, q, intArrayOf(q), intArrayOf(-1)))
            }
        }
        return out
    }

    private fun line3Moves(s: FolkState): List<FolkMove> {
        val out = ArrayList<FolkMove>(24)
        if (s.turn == 0 && s.p0 < 3) {
            for (p in 0 until n) if (s.b[p] == 0) out.add(FolkMove(-1, p, intArrayOf(p), intArrayOf(-1)))
            return out
        }
        if (s.turn == 1 && s.p1 < 3) {
            for (p in 0 until n) if (s.b[p] == 0) out.add(FolkMove(-1, p, intArrayOf(p), intArrayOf(-1)))
            return out
        }
        return slideMoves(s) { _, _ -> true }
    }

    private fun alquerqueMoves(s: FolkState): List<FolkMove> {
        val me = s.turn + 1
        // 先找吃子（强制），连吃到底
        val chains = ArrayList<FolkMove>(16)
        val path = IntArray(n)
        val caps = IntArray(n)
        for (p in 0 until n) {
            if (s.b[p] != me) continue
            val b = s.b.copyOf()
            b[p] = 0
            alquerqueDfs(b, p, p, me, path, 0, caps, chains)
        }
        if (chains.isNotEmpty()) {
            val max = chains.maxOf { it.steps.size }
            return chains.filter { it.steps.size == max }
        }
        return slideMoves(s) { _, _ -> true }
    }

    private fun alquerqueDfs(b: IntArray, from: Int, cur: Int, me: Int, path: IntArray, depth: Int, caps: IntArray, out: MutableList<FolkMove>) {
        var extended = false
        for (q in spec.adj[cur]) {
            val t = b[q]
            if (t == 0 || t == me) continue
            val nr = 2 * (q / 5) - (cur / 5)
            val nc = 2 * (q % 5) - (cur % 5)
            if (nr !in 0..4 || nc !in 0..4) continue
            val land = nr * 5 + nc
            if (b[land] != 0) continue
            extended = true
            b[q] = 0
            b[land] = me
            path[depth] = land
            caps[depth] = q
            alquerqueDfs(b, from, land, me, path, depth + 1, caps, out)
            b[land] = 0
            b[q] = t
        }
        if (!extended && depth > 0) {
            out.add(FolkMove(from, path[depth - 1], path.copyOf(depth), caps.copyOf(depth)))
        }
    }

    private fun melonMoves(s: FolkState): List<FolkMove> {
        return slideMoves(s) { _, _ -> true }
    }

    // ---------------------------------------------------------------- 执行着法
    fun apply(s: FolkState, m: FolkMove): FolkState {
        val nb = s.b.copyOf()
        val me = s.turn + 1
        if (m.from >= 0) nb[m.from] = 0
        for (i in m.steps.indices) {
            nb[m.steps[i]] = me
            val c = m.caps[i]
            if (c >= 0) nb[c] = 0
        }
        var np0 = s.p0
        var np1 = s.p1
        if (m.from < 0) {
            if (s.turn == 0) np0++ else np1++
        }
        if (spec.kind == FolkKind.MELON) captureMelon(nb, 3 - me)
        return FolkState(nb, 1 - s.turn, np0, np1, s.ply + 1)
    }

    /** 西瓜棋：移动后，对方无「气」的整块棋子被提掉（同围棋提子）。 */
    private fun captureMelon(b: IntArray, victim: Int) {
        val seen = BooleanArray(n)
        val stack = IntArray(n)
        val group = IntArray(n)
        for (p in 0 until n) {
            if (b[p] != victim || seen[p]) continue
            var top = 0
            var gs = 0
            stack[top++] = p
            seen[p] = true
            var libs = 0
            while (top > 0) {
                val q = stack[--top]
                group[gs++] = q
                for (r in spec.adj[q]) {
                    if (b[r] == 0) libs++
                    else if (b[r] == victim && !seen[r]) {
                        seen[r] = true
                        stack[top++] = r
                    }
                }
            }
            if (libs == 0) for (k in 0 until gs) b[group[k]] = 0
        }
    }

    // ---------------------------------------------------------------- 胜负判定
    fun hasLine(b: IntArray, side: Int): Boolean {
        for (l in spec.lines) if (b[l[0]] == side && b[l[1]] == side && b[l[2]] == side) return true
        return false
    }

    /** -1 未结束；0 玩家胜；1 电脑胜。 */
    fun result(s: FolkState): Int {
        when (spec.kind) {
            FolkKind.LINE3 -> {
                if (hasLine(s.b, 1)) return 0
                if (hasLine(s.b, 2)) return 1
                if (moves(s).isEmpty()) return 1 - s.turn
                return -1
            }
            FolkKind.BLOCKADE -> {
                if (moves(s).isEmpty()) return 1 - s.turn
                return -1
            }
            FolkKind.HORN -> {
                for (p in spec.goal1) if (s.b[p] == 2) return 1
                val mm = moves(s)
                if (mm.isEmpty()) return 1 - s.turn
                return -1
            }
            FolkKind.ALQUERQUE, FolkKind.MELON -> {
                var c0 = 0
                var c1 = 0
                for (v in s.b) {
                    if (v == 1) c0++ else if (v == 2) c1++
                }
                if (c0 == 0) return 1
                if (c1 == 0) return 0
                if (moves(s).isEmpty()) return 1 - s.turn
                return -1
            }
        }
    }

    // ---------------------------------------------------------------- 评估函数（side 0 视角）
    private fun eval0(s: FolkState): Int {
        val b = s.b
        when (spec.kind) {
            FolkKind.LINE3 -> {
                var sc = 0
                for (l in spec.lines) {
                    var a = 0
                    var e = 0
                    for (p in l) {
                        if (b[p] == 1) a++ else if (b[p] == 2) e++
                    }
                    if (a > 0 && e == 0) sc += if (a == 2) 30 else 6
                    if (e > 0 && a == 0) sc -= if (e == 2) 30 else 6
                }
                return sc
            }
            FolkKind.BLOCKADE, FolkKind.HORN -> {
                if (spec.kind == FolkKind.HORN) {
                    var bp = -1
                    for (p in 0 until n) if (b[p] == 2) bp = p
                    if (bp < 0) return MATE
                    val lv = spec.levelOf[bp]
                    // 黑子越靠近底部（层号越大）对白方越不利
                    var sc = -lv * 14
                    // 白子靠近黑子、封锁其可动方向则有利
                    for (p in 0 until n) if (b[p] == 1) sc += 3 - abs(spec.levelOf[p] - lv)
                    return sc
                }
                val me = s.turn + 1
                return 0 // 由 mobility 项处理
            }
            FolkKind.ALQUERQUE -> {
                var sc = 0
                for (v in b) {
                    if (v == 1) sc += 12 else if (v == 2) sc -= 12
                }
                return sc
            }
            FolkKind.MELON -> {
                var sc = 0
                for (v in b) {
                    if (v == 1) sc += 20 else if (v == 2) sc -= 20
                }
                // 气数
                for (p in 0 until n) {
                    if (b[p] == 0) continue
                    var libs = 0
                    for (q in spec.adj[p]) if (b[q] == 0) libs++
                    sc += if (b[p] == 1) libs else -libs
                }
                return sc
            }
        }
    }

    /** 从 s.turn 一方视角的评估（含机动性）。 */
    private fun evalForSide(s: FolkState): Int {
        var v = eval0(s)
        if (s.turn == 1) v = -v
        val mm = moves(s).size
        v += mm * 3
        return v
    }

    // ---------------------------------------------------------------- 电脑选着
    private var deadline = 0L
    private var aborted = false

    fun choose(s: FolkState, level: Int, rng: Random): FolkMove? {
        val root = moves(s)
        if (root.isEmpty()) return null
        if (level <= 1) return root[rng.nextInt(root.size)]
        val maxDepth = when (level) {
            2 -> 1
            3 -> 2
            4 -> 3
            else -> 4
        }
        val budgetMs = when (level) {
            2 -> 60; 3 -> 200; 4 -> 450; else -> 900
        }
        deadline = System.nanoTime() + budgetMs * 1_000_000L
        aborted = false
        var order = root
        var best = root[0]
        var bestScore = -INF
        for (d in 1..maxDepth) {
            var alpha = -INF
            var iterBest = -1
            var iterScore = -INF
            val scores = IntArray(order.size)
            for (i in order.indices) {
                val sc = -negamax(apply(s, order[i]), d - 1, -INF, -alpha)
                scores[i] = sc
                if (sc > iterScore) {
                    iterScore = sc
                    iterBest = i
                }
                if (sc > alpha) alpha = sc
                if (aborted) break
            }
            if (iterBest >= 0 && (d == 1 || !aborted)) {
                best = order[iterBest]
                bestScore = iterScore
            }
            if (aborted || bestScore >= MATE - 10 || bestScore <= -MATE + 10) break
            val idx = order.indices.sortedByDescending { scores[it] }
            order = idx.map { order[it] }
            if (level <= 3) {
                // 低难度：在最高分的几手中随机挑一个，增加变化
                val ties = order.indices.filter { scores[idx[it]] == iterScore }
                if (ties.isNotEmpty()) best = order[ties[rng.nextInt(ties.size)]]
            }
        }
        return best
    }

    private fun negamax(s: FolkState, depth: Int, alpha0: Int, beta0: Int): Int {
        if ((System.nanoTime() and 1023L) == 0L && System.nanoTime() > deadline) aborted = true
        if (aborted) return 0
        val r = result(s)
        if (r != -1) return if (r == s.turn) MATE + depth else -(MATE + depth)
        if (depth <= 0) return evalForSide(s)
        var best = -INF
        var alpha = alpha0
        for (m in moves(s)) {
            val sc = -negamax(apply(s, m), depth - 1, -beta0, -alpha)
            if (sc > best) best = sc
            if (best > alpha) alpha = best
            if (alpha >= beta0 || aborted) break
        }
        return best
    }
}

/** 各棋种棋盘定义（坐标归一化到 0..1，供绘制与点击命中使用）。 */
object FolkSpecs {
    private fun ring(n: Int, r: Float, startDeg: Float, ox: Float = 0.5f, oy: Float = 0.5f): Pair<FloatArray, FloatArray> {
        val xs = FloatArray(n)
        val ys = FloatArray(n)
        for (i in 0 until n) {
            val a = Math.toRadians((startDeg + i * 360f / n).toDouble())
            xs[i] = ox + r * cos(a).toFloat()
            ys[i] = oy + r * sin(a).toFloat()
        }
        return xs to ys
    }

    // ---- 三子棋：3×3 九点，横竖斜相邻（含对角） ----
    val LINE3: FolkSpec by lazy {
        val xs = FloatArray(9) { 0.17f + (it % 3) * 0.33f }
        val ys = FloatArray(9) { 0.17f + (it / 3) * 0.33f }
        val lines = ArrayList<IntArray>()
        for (r in 0..2) lines.add(intArrayOf(r * 3, r * 3 + 1, r * 3 + 2))
        for (c in 0..2) lines.add(intArrayOf(c, c + 3, c + 6))
        lines.add(intArrayOf(0, 4, 8))
        lines.add(intArrayOf(2, 4, 6))
        // 沿「行、列、两条对角线」相邻（即八条线本身的相邻点），图面才清爽
        val adjSet = Array(9) { LinkedHashSet<Int>() }
        for (l in lines) for (i in 0 until 2) { adjSet[l[i]].add(l[i + 1]); adjSet[l[i + 1]].add(l[i]) }
        val adj = Array(9) { adjSet[it].toIntArray() }
        FolkSpec("line3", "三子棋", "THREE MEN'S MORRIS", FolkKind.LINE3, xs, ys, adj, lines)
    }

    // ---- 跳井游戏（裤裆棋 / 憋死牛）：缺左右两边的方形 + 两条斜线，共 5 点 ----
    val TIAOJING: FolkSpec by lazy {
        val xs = floatArrayOf(0.2f, 0.8f, 0.5f, 0.2f, 0.8f)
        val ys = floatArrayOf(0.18f, 0.18f, 0.5f, 0.82f, 0.82f)
        // 缺底边的正方形 + 两条对角线：左上 0、右上 1、中心 2、左下 3、右下 4
        val adj = arrayOf(
            intArrayOf(1, 3, 2),
            intArrayOf(0, 4, 2),
            intArrayOf(0, 1, 3, 4),
            intArrayOf(0, 2),
            intArrayOf(1, 2),
        )
        FolkSpec("tiaojing", "跳井游戏", "TIAOJING", FolkKind.BLOCKADE, xs, ys, adj, init0 = intArrayOf(3, 4), init1 = intArrayOf(0, 1))
    }

    // ---- 斜方棋：大正方形 + 内接菱形（含中心），共 13 点，双方各 5 子 ----
    val XIEFANG: FolkSpec by lazy {
        val xs = floatArrayOf(
            0.08f, 0.92f, 0.92f, 0.08f,   // 四角 0..3
            0.50f, 0.92f, 0.50f, 0.08f,   // 四边中点 4..7
            0.71f, 0.71f, 0.29f, 0.29f,   // 菱形边中点 8..11
            0.50f,                        // 中心 12
        )
        val ys = floatArrayOf(0.08f, 0.08f, 0.92f, 0.92f, 0.08f, 0.50f, 0.92f, 0.50f, 0.29f, 0.71f, 0.71f, 0.29f, 0.50f)
        val adj = arrayOf(
            intArrayOf(1, 3, 7, 4),   // 左上角：上边、左边
            intArrayOf(0, 2, 4, 5),
            intArrayOf(1, 3, 5, 6),
            intArrayOf(0, 2, 6, 7),
            intArrayOf(0, 1, 8, 11),  // 上边中点
            intArrayOf(1, 2, 8, 9),   // 右边中点
            intArrayOf(2, 3, 9, 10),  // 下边中点
            intArrayOf(3, 0, 10, 11), // 左边中点
            intArrayOf(4, 5, 12),
            intArrayOf(5, 6, 12),
            intArrayOf(6, 7, 12),
            intArrayOf(7, 4, 12),
            intArrayOf(8, 9, 10, 11),
        )
        FolkSpec(
            "xiefang", "斜方棋", "XIEFANG", FolkKind.BLOCKADE, xs, ys, adj,
            init0 = intArrayOf(3, 2, 6, 10, 9), init1 = intArrayOf(0, 1, 4, 11, 8),
        )
    }

    // ---- 牛角棋：13 点牛角形。尖 0；第 k 层左右两点 2k-1 / 2k（k=1..6），底部为 11、12 ----
    val HORN: FolkSpec by lazy {
        val xs = FloatArray(13)
        val ys = FloatArray(13)
        val lv = IntArray(13)
        xs[0] = 0.5f; ys[0] = 0.07f; lv[0] = 0
        for (k in 1..6) {
            val y = 0.07f + k * 0.145f
            xs[2 * k - 1] = 0.5f - k * 0.075f
            xs[2 * k] = 0.5f + k * 0.075f
            ys[2 * k - 1] = y; ys[2 * k] = y
            lv[2 * k - 1] = k; lv[2 * k] = k
        }
        val adj = Array(13) { ArrayList<Int>() }
        fun link(a: Int, b: Int) { if (b !in adj[a]) adj[a].add(b); if (a !in adj[b]) adj[b].add(a) }
        // 左链 0-1-3-5-7-9-11，右链 0-2-4-6-8-10-12，同层两点横线相连
        link(0, 1); link(0, 2)
        for (k in 1..5) {
            link(2 * k - 1, 2 * (k + 1) - 1)
            link(2 * k, 2 * (k + 1))
        }
        for (k in 1..6) link(2 * k - 1, 2 * k)
        FolkSpec(
            "horn", "牛角棋", "HORN", FolkKind.HORN, xs, ys, Array(13) { adj[it].toIntArray() },
            init0 = intArrayOf(11, 12), init1 = intArrayOf(10),
            goal1 = intArrayOf(11, 12), levelOf = lv,
        )
    }

    // ---- 奥雀雀棋（Alquerque）：5×5 共 25 点，横竖斜相邻，双方各 12 子 ----
    val ALQUERQUE: FolkSpec by lazy {
        val xs = FloatArray(25) { 0.09f + (it % 5) * 0.205f }
        val ys = FloatArray(25) { 0.09f + (it / 5) * 0.205f }
        val adj = Array(25) { i ->
            val r = i / 5
            val c = i % 5
            (0..24).filter { j ->
                val dr = j / 5 - r
                val dc = j % 5 - c
                j != i && abs(dr) <= 1 && abs(dc) <= 1
            }.toIntArray()
        }
        val i0 = IntArray(12)
        val i1 = IntArray(12)
        var k0 = 0
        var k1 = 0
        for (p in 0..24) {
            val r = p / 5
            val c = p % 5
            when {
                r >= 3 || (r == 2 && c >= 3) -> i0[k0++] = p
                r <= 1 || (r == 2 && c <= 1) -> i1[k1++] = p
            }
        }
        FolkSpec("alquerque", "奥雀雀棋", "ALQUERQUE", FolkKind.ALQUERQUE, xs, ys, adj, init0 = i0, init1 = i1)
    }

    // ---- 西瓜棋：圆盘 21 点（中心 + 4 + 8 + 8 三环），双方各 6 子 ----
    val MELON: FolkSpec by lazy {
        val xs = FloatArray(21)
        val ys = FloatArray(21)
        xs[0] = 0.5f; ys[0] = 0.5f
        val (r1x, r1y) = ring(4, 0.175f, 0f)
        val (r2x, r2y) = ring(8, 0.33f, 0f)
        val (r3x, r3y) = ring(8, 0.475f, 0f)
        for (i in 0..3) { xs[1 + i] = r1x[i]; ys[1 + i] = r1y[i] }
        for (i in 0..7) { xs[5 + i] = r2x[i]; ys[5 + i] = r2y[i] }
        for (i in 0..7) { xs[13 + i] = r3x[i]; ys[13 + i] = r3y[i] }
        val adj = Array(21) { ArrayList<Int>() }
        fun link(a: Int, b: Int) { if (b !in adj[a]) adj[a].add(b); if (a !in adj[b]) adj[b].add(a) }
        for (i in 0..3) link(0, 1 + i)
        for (k in 0..3) {
            val ang = k * 90
            val s1 = 1 + k
            link(s1, 5 + ((2 * k - 1 + 8) % 8))
            link(s1, 5 + (2 * k) % 8)
            link(s1, 5 + (2 * k + 1) % 8)
        }
        for (i in 0..7) link(5 + i, 5 + (i + 1) % 8)
        for (i in 0..7) link(5 + i, 13 + i)
        for (i in 0..7) link(13 + i, 13 + (i + 1) % 8)
        // 初始：下方 6 点（225°、270°、315° → 环 2/3 的 j=5,6,7）归玩家，上方（j=1,2,3）归电脑
        // 角度以屏幕坐标计：j=1,2,3 → 45°/90°/135° 位于下方 → 玩家在下方
        val i0 = intArrayOf(5 + 1, 5 + 2, 5 + 3, 13 + 1, 13 + 2, 13 + 3)
        val i1 = intArrayOf(5 + 5, 5 + 6, 5 + 7, 13 + 5, 13 + 6, 13 + 7)
        FolkSpec("melon", "西瓜棋", "WATERMELON", FolkKind.MELON, xs, ys, Array(21) { adj[it].toIntArray() }, init0 = i0, init1 = i1)
    }

    val ALL: List<FolkSpec> = listOf(LINE3, TIAOJING, XIEFANG, HORN, ALQUERQUE, MELON)

    fun byId(id: String): FolkSpec = ALL.first { it.id == id }
}