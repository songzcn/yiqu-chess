package com.loomy.yiqu.game.go

/** 围棋棋盘几何：相邻关系、星位、影响值计算。 */
class GoGeometry(val size: Int) {
    val n: Int = size * size
    val nb: Array<IntArray> = Array(n) { idx ->
        val r = idx / size
        val c = idx % size
        var k = 0
        val tmp = IntArray(4)
        if (r > 0) tmp[k++] = (r - 1) * size + c
        if (r < size - 1) tmp[k++] = (r + 1) * size + c
        if (c > 0) tmp[k++] = r * size + c - 1
        if (c < size - 1) tmp[k++] = r * size + c + 1
        tmp.copyOf(k)
    }

    val starPoints: IntArray = run {
        val coords = when (size) {
            9 -> intArrayOf(2, 4, 6)
            13 -> intArrayOf(3, 6, 9)
            else -> intArrayOf(3, 9, 15)
        }
        val list = ArrayList<Int>()
        for (r in coords) for (c in coords) list.add(r * size + c)
        list.toIntArray()
    }

    private val absBuf = IntArray(64)

    /**
     * 点 p 受棋盘上棋子影响的强度：黑为正、白为负，距离越远衰减越快。
     * 只统计曼哈顿距离不超过 R 的棋子。
     */
    fun influenceAt(cells: ByteArray, p: Int, R: Int): Int {
        val pr = p / size
        val pc = p % size
        var sum = 0
        for (dr in -R..R) {
            val rr = pr + dr
            if (rr < 0 || rr >= size) continue
            val rem = R - (if (dr < 0) -dr else dr)
            val rowBase = rr * size
            val c0 = if (pc - rem < 0) 0 else pc - rem
            val c1 = if (pc + rem > size - 1) size - 1 else pc + rem
            for (cc in c0..c1) {
                val v = cells[rowBase + cc].toInt()
                if (v == 0) continue
                val d = (if (dr < 0) -dr else dr) + (if (cc < pc) pc - cc else cc - pc)
                val w = R + 1 - d
                sum += (if (v == 1) w else -w)
            }
        }
        return sum
    }
}

/** 棋组信息。 */
class GroupInfo(val color: Int, val size: Int, val liberties: Int, val libertyPoint: Int)

/** 一次落子的结果。 */
class PlayOutcome(
    val ok: Boolean,
    val captured: Int,
    val capturedPositions: IntArray,
    val ownLibs: Int,
    val ownSize: Int,
    val ko: Int,
)

object GoRules {
    val ILLEGAL = PlayOutcome(false, 0, IntArray(0), 0, 0, -1)

    /** 洪泛填充，求 idx 所在棋组的信息（气已去重）。stones 可为 null；若提供，返回棋组所有点。 */
    fun groupInfo(cells: ByteArray, geo: GoGeometry, idx: Int, stonesOut: IntArray? = null): GroupInfo {
        val color = cells[idx].toInt()
        if (color == 0) return GroupInfo(0, 0, 0, -1)
        val n = geo.n
        val seen = BooleanArray(n)
        val seenLib = BooleanArray(n)
        val stack = IntArray(n)
        var top = 0
        stack[top++] = idx
        seen[idx] = true
        var count = 0
        var libs = 0
        var libPoint = -1
        while (top > 0) {
            val p = stack[--top]
            if (stonesOut != null) stonesOut[count] = p
            count++
            for (q in geo.nb[p]) {
                val v = cells[q].toInt()
                if (v == color) {
                    if (!seen[q]) {
                        seen[q] = true
                        stack[top++] = q
                    }
                } else if (v == 0) {
                    if (!seenLib[q]) {
                        seenLib[q] = true
                        libs++
                        libPoint = q
                    }
                }
            }
        }
        return GroupInfo(color, count, libs, libPoint)
    }

    /**
     * 尝试在 idx 落子（color: 1 黑，2 白）。合法时直接修改 cells 并返回结果；不合法时 cells 保持不变。
     * 采用“气”的精确统计（洪泛过程中只统计不重复的气）。
     */
    fun tryPlay(cells: ByteArray, geo: GoGeometry, idx: Int, color: Int, koPoint: Int): PlayOutcome {
        if (idx < 0 || idx >= geo.n) return ILLEGAL
        if (cells[idx].toInt() != 0) return ILLEGAL
        if (idx == koPoint) return ILLEGAL
        val opp = 3 - color
        val n = geo.n
        val seen = BooleanArray(n)
        val stack = IntArray(n)
        cells[idx] = color.toByte()

        var captured = 0
        var capBuf = IntArray(8)
        // 提掉相邻的无气白/黑棋
        for (q in geo.nb[idx]) {
            if (cells[q].toInt() != opp || seen[q]) continue
            // 洪泛
            var top = 0
            stack[top++] = q
            seen[q] = true
            val group = IntArray(24)
            var gs = 0
            var libs = 0
            var overflow = false
            while (top > 0) {
                val p = stack[--top]
                if (gs < group.size) group[gs++] = p else overflow = true
                for (r in geo.nb[p]) {
                    val v = cells[r].toInt()
                    if (v == opp) {
                        if (!seen[r]) {
                            seen[r] = true
                            stack[top++] = r
                        }
                    } else if (v == 0) {
                        libs++
                    }
                }
            }
            if (libs == 0) {
                // 提子
                val stones = if (overflow) collectGroup(cells, geo, q) else group.copyOf(gs)
                for (s in stones) cells[s] = 0
                if (captured + stones.size > capBuf.size) capBuf = capBuf.copyOf(captured + stones.size + 8)
                for (s in stones) capBuf[captured++] = s
            }
        }

        // 检查自身气
        val own = groupInfo(cells, geo, idx)
        if (own.liberties == 0) {
            // 自杀：还原
            for (i in 0 until captured) cells[capBuf[i]] = opp.toByte()
            cells[idx] = 0
            return ILLEGAL
        }
        val newKo = if (captured == 1 && own.size == 1 && own.liberties == 1) capBuf[0] else -1
        val caps = capBuf.copyOf(captured)
        return PlayOutcome(true, captured, caps, own.liberties, own.size, newKo)
    }

    fun collectGroup(cells: ByteArray, geo: GoGeometry, idx: Int): IntArray {
        val color = cells[idx].toInt()
        val seen = BooleanArray(geo.n)
        val stack = IntArray(geo.n)
        val out = IntArray(geo.n)
        var top = 0
        var cnt = 0
        stack[top++] = idx
        seen[idx] = true
        while (top > 0) {
            val p = stack[--top]
            out[cnt++] = p
            for (q in geo.nb[p]) {
                if (cells[q].toInt() == color && !seen[q]) {
                    seen[q] = true
                    stack[top++] = q
                }
            }
        }
        return out.copyOf(cnt)
    }

    /** 精确计算棋组的气（不重复计数）。 */
    fun exactLiberties(cells: ByteArray, geo: GoGeometry, idx: Int): Int {
        val color = cells[idx].toInt()
        val n = geo.n
        val seen = BooleanArray(n)
        val seenLib = BooleanArray(n)
        val stack = IntArray(n)
        var top = 0
        stack[top++] = idx
        seen[idx] = true
        var libs = 0
        while (top > 0) {
            val p = stack[--top]
            for (q in geo.nb[p]) {
                val v = cells[q].toInt()
                if (v == 0) {
                    if (!seenLib[q]) {
                        seenLib[q] = true
                        libs++
                    }
                } else if (v == color && !seen[q]) {
                    seen[q] = true
                    stack[top++] = q
                }
            }
        }
        return libs
    }

    /** 精确定位棋组的气（不重复）。 */
    fun libertyPoints(cells: ByteArray, geo: GoGeometry, idx: Int): IntArray {
        val color = cells[idx].toInt()
        val n = geo.n
        val seen = BooleanArray(n)
        val seenLib = BooleanArray(n)
        val stack = IntArray(n)
        val out = IntArray(n)
        var cnt = 0
        var top = 0
        stack[top++] = idx
        seen[idx] = true
        while (top > 0) {
            val p = stack[--top]
            for (q in geo.nb[p]) {
                val v = cells[q].toInt()
                if (v == 0) {
                    if (!seenLib[q]) {
                        seenLib[q] = true
                        out[cnt++] = q
                    }
                } else if (v == color && !seen[q]) {
                    seen[q] = true
                    stack[top++] = q
                }
            }
        }
        return out.copyOf(cnt)
    }
}

/** 终局数子结果（中国规则：子 + 围住的空点，白方加贴目）。 */
class GoScoreResult(val black: Double, val white: Double, val komi: Double) {
    val blackWins: Boolean get() = black > white
    val diff: Double get() = black - white
}

/** 一盘围棋的局面。 */
class GoPosition(val geo: GoGeometry) {
    val size: Int = geo.size
    val n: Int = geo.n
    val cells = ByteArray(n)
    var ko: Int = -1
    var toMove: Int = 1 // 1 黑，2 白
    var capturesBlack: Int = 0 // 黑方提掉的白子数
    var capturesWhite: Int = 0 // 白方提掉的黑子数
    var consecutivePasses: Int = 0
    var moveNumber: Int = 0
    var lastMove: Int = -1

    fun copy(): GoPosition {
        val p = GoPosition(geo)
        cells.copyInto(p.cells)
        p.ko = ko
        p.toMove = toMove
        p.capturesBlack = capturesBlack
        p.capturesWhite = capturesWhite
        p.consecutivePasses = consecutivePasses
        p.moveNumber = moveNumber
        p.lastMove = lastMove
        return p
    }

    /** 落子；返回提子数，不合法返回 -1。 */
    fun play(idx: Int): Int {
        val out = GoRules.tryPlay(cells, geo, idx, toMove, ko)
        if (!out.ok) return -1
        if (toMove == 1) capturesBlack += out.captured else capturesWhite += out.captured
        ko = out.ko
        lastMove = idx
        consecutivePasses = 0
        moveNumber++
        toMove = 3 - toMove
        return out.captured
    }

    fun pass() {
        consecutivePasses++
        ko = -1
        lastMove = -1
        moveNumber++
        toMove = 3 - toMove
    }

    fun isLegal(idx: Int): Boolean {
        if (idx < 0 || idx >= n) return false
        if (cells[idx].toInt() != 0 || idx == ko) return false
        val copy = cells.copyOf()
        return GoRules.tryPlay(copy, geo, idx, toMove, ko).ok
    }

    /** 数子：返回黑、白（含贴目）的“子+地”。territory 可输出每点归属：1 黑地，2 白地，0 中立。 */
    fun score(komi: Double = 7.5, territory: ByteArray? = null): GoScoreResult {
        val visited = BooleanArray(n)
        var black = 0.0
        var white = 0.0
        val terr = ByteArray(n)
        val stack = IntArray(n)
        val region = IntArray(n)
        for (i in 0 until n) {
            val v = cells[i].toInt()
            if (v == 1) {
                black += 1.0
                continue
            }
            if (v == 2) {
                white += 1.0
                continue
            }
            if (visited[i]) continue
            // 空的区域
            var top = 0
            var cnt = 0
            var touchBlack = false
            var touchWhite = false
            stack[top++] = i
            visited[i] = true
            while (top > 0) {
                val p = stack[--top]
                region[cnt++] = p
                for (q in geo.nb[p]) {
                    val cv = cells[q].toInt()
                    if (cv == 0) {
                        if (!visited[q]) {
                            visited[q] = true
                            stack[top++] = q
                        }
                    } else if (cv == 1) {
                        touchBlack = true
                    } else {
                        touchWhite = true
                    }
                }
            }
            if (touchBlack && !touchWhite) {
                black += cnt
                for (k in 0 until cnt) terr[region[k]] = 1
            } else if (touchWhite && !touchBlack) {
                white += cnt
                for (k in 0 until cnt) terr[region[k]] = 2
            }
        }
        if (territory != null) {
            for (i in 0 until n) {
                val v = cells[i].toInt()
                territory[i] = if (v == 1) 1.toByte() else if (v == 2) 2.toByte() else terr[i]
            }
        }
        return GoScoreResult(black, white + komi, komi)
    }
}