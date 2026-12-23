package com.loomy.yiqu.game.junqi

import kotlin.math.abs
import kotlin.random.Random

/** 军棋棋子种类。 */
object JunqiType {
    const val SILING = 0      // 司令
    const val JUNZHANG = 1    // 军长
    const val SHIZHANG = 2    // 师长
    const val LVZHANG = 3     // 旅长
    const val TUANZHANG = 4   // 团长
    const val YINGZHANG = 5   // 营长
    const val LIANZHANG = 6   // 连长
    const val PAIZHANG = 7    // 排长
    const val GONGBING = 8    // 工兵
    const val ZHADAN = 9      // 炸弹
    const val DILEI = 10      // 地雷
    const val JUNQI = 11      // 军旗
    const val COUNT = 12

    /** 军官军衔（大→小），特殊子为 0。 */
    val RANK = intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0, 0, 0)
    val CHARS = arrayOf("司", "军", "师", "旅", "团", "营", "连", "排", "兵", "炸", "雷", "旗")
    val NAMES = arrayOf("司令", "军长", "师长", "旅长", "团长", "营长", "连长", "排长", "工兵", "炸弹", "地雷", "军旗")
    val COUNTS = intArrayOf(1, 1, 2, 2, 2, 2, 3, 3, 3, 2, 3, 1)

    /** 评估用子力价值（军旗用极大值表示胜负）。 */
    val VALUE = doubleArrayOf(90.0, 62.0, 46.0, 34.0, 25.0, 18.0, 12.0, 8.0, 9.0, 30.0, 25.0, 100000.0)

    const val SEAT_SIZE = 25

    fun isOfficer(t: Int): Boolean = t <= GONGBING
    fun canMove(t: Int): Boolean = t != DILEI && t != JUNQI

    /** 25 枚棋子按固定顺序排布：索引 0..18 为军官/工兵，19..20 炸弹，21..23 地雷，24 军旗。 */
    val ROSTER: IntArray = run {
        val a = IntArray(SEAT_SIZE)
        var k = 0
        for (t in 0 until COUNT) {
            repeat(COUNTS[t]) { a[k++] = t }
        }
        a
    }
    const val K_FLAG = 24
    val MINES = intArrayOf(21, 22, 23)
    val BOMBS = intArrayOf(19, 20)
}

/** 棋盘几何与连线（2 人 5×12 共 60 点；4 人十字形 + 九宫共 129 点）。 */
class JunqiSpec(
    val four: Boolean,
    val seats: Int,
    val count: Int,
    val gridW: Int,
    val gridH: Int,
    val x: IntArray,
    val y: IntArray,
    val region: IntArray,      // 所属座位；九宫为 -1
    val lr: IntArray,          // 本方局部行（0 = 锋线，5 = 端线）；九宫为 -1
    val lc: IntArray,          // 本方局部列（0..4）；九宫为 -1
    val camp: BooleanArray,
    val hq: BooleanArray,
    val rail: BooleanArray,
    val roadNb: Array<IntArray>,
    val railNb: Array<IntArray>,
    val railLines: Array<IntArray>,
    val linesThrough: Array<IntArray>,
)

object JunqiSpecs {
    val two: JunqiSpec by lazy { buildTwo() }
    val four: JunqiSpec by lazy { buildFour() }

    private fun buildTwo(): JunqiSpec {
        val w = 5
        val h = 12
        val n = w * h
        val x = IntArray(n) { it % w }
        val y = IntArray(n) { it / w }
        val region = IntArray(n)
        val lr = IntArray(n)
        val lc = IntArray(n)
        val camp = BooleanArray(n)
        val hq = BooleanArray(n)
        val rail = BooleanArray(n)
        for (i in 0 until n) {
            val row = y[i]
            val col = x[i]
            if (row <= 5) {
                region[i] = 1
                lr[i] = 5 - row
            } else {
                region[i] = 0
                lr[i] = row - 6
            }
            lc[i] = col
            val r = lr[i]
            val c = lc[i]
            camp[i] = (r == 1 && (c == 1 || c == 3)) || (r == 2 && c == 2) || (r == 3 && (c == 1 || c == 3))
            hq[i] = r == 5 && (c == 1 || c == 3)
            rail[i] = r == 0 || r == 4 || ((c == 0 || c == 4) && r <= 4)
        }
        // 铁路线
        val lines = ArrayList<IntArray>()
        for (row in intArrayOf(1, 5, 6, 10)) lines.add(IntArray(5) { row * w + it })
        for (col in intArrayOf(0, 4)) lines.add(IntArray(10) { (it + 1) * w + col })
        lines.add(intArrayOf(5 * w + 2, 6 * w + 2))

        // 公路（含行营斜线）
        val roadList = Array(n) { ArrayList<Int>() }
        for (i in 0 until n) {
            for (dx in -1..1) for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x[i] + dx
                val ny = y[i] + dy
                if (nx !in 0 until w || ny !in 0 until h) continue
                val j = ny * w + nx
                if (dx != 0 && dy != 0) {
                    // 斜线只与行营相连
                    if (!camp[i] && !camp[j]) continue
                }
                // 山界：第 5、6 行之间只有 0、2、4 列相通
                val lo = minOf(y[i], ny)
                val hi = maxOf(y[i], ny)
                if (lo == 5 && hi == 6 && dx == 0 && (x[i] == 1 || x[i] == 3)) continue
                if (lo == 5 && hi == 6 && dx != 0) continue
                roadList[i].add(j)
            }
        }
        return finish(false, 2, n, w, h, x, y, region, lr, lc, camp, hq, rail, roadList, lines)
    }

    private fun buildFour(): JunqiSpec {
        val w = 17
        val h = 17
        val xList = ArrayList<Int>()
        val yList = ArrayList<Int>()
        val regionList = ArrayList<Int>()
        val lrList = ArrayList<Int>()
        val lcList = ArrayList<Int>()
        val campList = ArrayList<Boolean>()
        val hqList = ArrayList<Boolean>()
        val railList = ArrayList<Boolean>()
        val map = IntArray(w * h) { -1 }

        fun add(px: Int, py: Int, reg: Int, r: Int, c: Int, isCamp: Boolean, isHq: Boolean, isRail: Boolean) {
            val idx = xList.size
            map[py * w + px] = idx
            xList.add(px); yList.add(py); regionList.add(reg); lrList.add(r); lcList.add(c)
            campList.add(isCamp); hqList.add(isHq); railList.add(isRail)
        }

        for (seat in 0..3) {
            for (r in 0..5) for (c in 0..4) {
                val px: Int
                val py: Int
                when (seat) {
                    0 -> { px = 6 + c; py = 11 + r }      // 南（玩家）
                    1 -> { px = 11 + r; py = 6 + c }      // 东
                    2 -> { px = 6 + c; py = 5 - r }       // 北（对家）
                    else -> { px = 5 - r; py = 6 + c }    // 西
                }
                val isCamp = (r == 1 && (c == 1 || c == 3)) || (r == 2 && c == 2) || (r == 3 && (c == 1 || c == 3))
                val isHq = r == 5 && (c == 1 || c == 3)
                val isRail = r == 0 || r == 4 || ((c == 0 || c == 4) && r <= 4)
                add(px, py, seat, r, c, isCamp, isHq, isRail)
            }
        }
        // 九宫 3×3（坐标各差 2）
        for (py in intArrayOf(6, 8, 10)) for (px in intArrayOf(6, 8, 10)) {
            add(px, py, -1, -1, -1, false, false, true)
        }
        val n = xList.size // 129
        val x = xList.toIntArray()
        val y = yList.toIntArray()
        val region = regionList.toIntArray()
        val lr = lrList.toIntArray()
        val lc = lcList.toIntArray()
        val camp = campList.toBooleanArray()
        val hq = hqList.toBooleanArray()
        val rail = railList.toBooleanArray()

        // 公路
        val roadList = Array(n) { ArrayList<Int>() }
        for (i in 0 until n) {
            for (dx in -1..1) for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x[i] + dx
                val ny = y[i] + dy
                if (nx !in 0 until w || ny !in 0 until h) continue
                val j = map[ny * w + nx]
                if (j < 0) continue
                if (dx != 0 && dy != 0 && !(camp[i] || camp[j])) continue
                roadList[i].add(j)
            }
        }

        // 铁路线
        val lines = ArrayList<IntArray>()
        fun hLine(py: Int, xs: IntArray) {
            lines.add(IntArray(xs.size) { map[py * w + xs[it]] })
        }
        fun vLine(px: Int, ys: IntArray) {
            lines.add(IntArray(ys.size) { map[ys[it] * w + px] })
        }
        val r1 = intArrayOf(1, 2, 3, 4, 5, 6, 8, 10, 11, 12, 13, 14, 15)
        hLine(1, intArrayOf(6, 7, 8, 9, 10))
        hLine(5, intArrayOf(6, 7, 8, 9, 10))
        hLine(6, r1)
        hLine(8, intArrayOf(5, 6, 8, 10, 11))
        hLine(10, r1)
        hLine(11, intArrayOf(6, 7, 8, 9, 10))
        hLine(15, intArrayOf(6, 7, 8, 9, 10))
        vLine(1, intArrayOf(6, 7, 8, 9, 10))
        vLine(5, intArrayOf(6, 7, 8, 9, 10))
        vLine(6, r1)
        vLine(8, intArrayOf(5, 6, 8, 10, 11))
        vLine(10, r1)
        vLine(11, intArrayOf(6, 7, 8, 9, 10))
        vLine(15, intArrayOf(6, 7, 8, 9, 10))
        // 四个角上的弧形铁路
        lines.add(intArrayOf(map[5 * w + 10], map[6 * w + 11]))
        lines.add(intArrayOf(map[11 * w + 10], map[10 * w + 11]))
        lines.add(intArrayOf(map[11 * w + 6], map[10 * w + 5]))
        lines.add(intArrayOf(map[6 * w + 5], map[5 * w + 6]))

        return finish(true, 4, n, w, h, x, y, region, lr, lc, camp, hq, rail, roadList, lines)
    }

    private fun finish(
        four: Boolean, seats: Int, n: Int, w: Int, h: Int,
        x: IntArray, y: IntArray, region: IntArray, lr: IntArray, lc: IntArray,
        camp: BooleanArray, hq: BooleanArray, rail: BooleanArray,
        roadList: Array<ArrayList<Int>>, lines: ArrayList<IntArray>,
    ): JunqiSpec {
        val roadNb = Array(n) { roadList[it].toIntArray() }
        val railSet = Array(n) { ArrayList<Int>() }
        val through = Array(n) { ArrayList<Int>() }
        lines.forEachIndexed { li, line ->
            for (k in 0 until line.size - 1) {
                val a = line[k]
                val b = line[k + 1]
                if (a < 0 || b < 0) continue
                if (!railSet[a].contains(b)) railSet[a].add(b)
                if (!railSet[b].contains(a)) railSet[b].add(a)
            }
            for (p in line) if (p >= 0 && !through[p].contains(li)) through[p].add(li)
        }
        return JunqiSpec(
            four = four, seats = seats, count = n, gridW = w, gridH = h,
            x = x, y = y, region = region, lr = lr, lc = lc, camp = camp, hq = hq, rail = rail,
            roadNb = roadNb,
            railNb = Array(n) { railSet[it].toIntArray() },
            railLines = Array(lines.size) { lines[it] },
            linesThrough = Array(n) { through[it].toIntArray() },
        )
    }
}

/** 碰子结果。 */
object JunqiBattle {
    const val ATTACKER_WINS = 0
    const val DEFENDER_WINS = 1
    const val BOTH_DIE = 2
    const val FLAG_CAPTURED = 3

    fun resolve(attackerType: Int, defenderType: Int): Int {
        if (defenderType == JunqiType.JUNQI) return FLAG_CAPTURED
        if (attackerType == JunqiType.ZHADAN || defenderType == JunqiType.ZHADAN) return BOTH_DIE
        if (defenderType == JunqiType.DILEI) {
            return if (attackerType == JunqiType.GONGBING) ATTACKER_WINS else DEFENDER_WINS
        }
        val a = JunqiType.RANK[attackerType]
        val d = JunqiType.RANK[defenderType]
        return if (a > d) ATTACKER_WINS else if (a == d) BOTH_DIE else DEFENDER_WINS
    }
}

/** 一次走子/碰子的记录，用于战报显示。outcome：-1 普通移动，0 吃子，1 被吃，2 同归于尽，3 夺旗。 */
class JunqiEvent(
    val attackerSeat: Int,
    val attackerType: Int,
    val defenderSeat: Int,
    val defenderType: Int,
    val outcome: Int,
    val from: Int,
    val to: Int,
)

/** 军棋对局状态。座位：2 人局 0 = 玩家（红，下方），1 = 电脑（蓝，上方）；4 人局 0 南（玩家）、1 东、2 北（对家）、3 西。 */
class JunqiState(val spec: JunqiSpec, val open: Boolean) {
    val n: Int = spec.count
    val seats: Int = spec.seats
    val pieces: Int = seats * JunqiType.SEAT_SIZE

    val pointOwner = IntArray(n) { -1 }
    val pieceIdAt = IntArray(n) { -1 }
    val pOwner = IntArray(pieces)
    val pType = IntArray(pieces)
    val pAlive = BooleanArray(pieces)
    val pRevealed = BooleanArray(pieces)
    val pMoved = BooleanArray(pieces)
    val pPos = IntArray(pieces) { -1 }
    val out = BooleanArray(seats)
    val flagRevealed = BooleanArray(seats)

    var turn: Int = 0
    var noBattle: Int = 0
    var moveNumber: Int = 0

    /** winner：-1 进行中；-2 和棋；否则为获胜方某个座位号（用 isAlly 判断归属）。 */
    var winner: Int = -1
    var winReason: String = ""

    init {
        for (s in 0 until seats) {
            for (k in 0 until JunqiType.SEAT_SIZE) {
                val pid = s * JunqiType.SEAT_SIZE + k
                pOwner[pid] = s
                pType[pid] = JunqiType.ROSTER[k]
            }
        }
    }

    fun clone(): JunqiState {
        val s = JunqiState(spec, open)
        pointOwner.copyInto(s.pointOwner)
        pieceIdAt.copyInto(s.pieceIdAt)
        pOwner.copyInto(s.pOwner)
        pType.copyInto(s.pType)
        pAlive.copyInto(s.pAlive)
        pRevealed.copyInto(s.pRevealed)
        pMoved.copyInto(s.pMoved)
        pPos.copyInto(s.pPos)
        out.copyInto(s.out)
        flagRevealed.copyInto(s.flagRevealed)
        s.turn = turn
        s.noBattle = noBattle
        s.moveNumber = moveNumber
        s.winner = winner
        s.winReason = winReason
        return s
    }

    fun isAlly(a: Int, b: Int): Boolean = a == b || (spec.four && (a + 2) % 4 == b)
    fun teamOf(seat: Int): Int = if (spec.four) seat % 2 else seat
    fun teamAlive(team: Int): Boolean {
        for (s in 0 until seats) if (teamOf(s) == team && !out[s]) return true
        return false
    }

    fun isVisibleTo(seat: Int, pid: Int): Boolean =
        open || pOwner[pid] == seat || pRevealed[pid]

    fun flagPos(seat: Int): Int {
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val pid = seat * JunqiType.SEAT_SIZE + k
            if (pType[pid] == JunqiType.JUNQI && pAlive[pid]) return pPos[pid]
        }
        return -1
    }

    /** 布置某座位的 25 枚棋子；positions[k] = 点位。 */
    fun setupSeat(seat: Int, positions: IntArray) {
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val pid = seat * JunqiType.SEAT_SIZE + k
            val p = positions[k]
            pAlive[pid] = true
            pPos[pid] = p
            pMoved[pid] = false
            pRevealed[pid] = false
            pointOwner[p] = seat
            pieceIdAt[p] = pid
        }
    }

    fun revealFlag(seat: Int) {
        flagRevealed[seat] = true
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val pid = seat * JunqiType.SEAT_SIZE + k
            if (pType[pid] == JunqiType.JUNQI && pAlive[pid]) pRevealed[pid] = true
        }
    }

    private fun addMove(res: IntArray, count: Int, used: BooleanArray, from: Int, to: Int): Int {
        if (used[to]) return count
        used[to] = true
        res[count] = (from shl 8) or to
        return count + 1
    }

    /** 生成 seat 的全部合法着法，编码 (from shl 8) or to。 */
    fun generateMoves(seat: Int): IntArray {
        val res = IntArray(512)
        var count = 0
        val used = BooleanArray(n)
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val pid = seat * JunqiType.SEAT_SIZE + k
            if (!pAlive[pid]) continue
            val t = pType[pid]
            if (t == JunqiType.DILEI || t == JunqiType.JUNQI) continue
            val from = pPos[pid]
            if (from < 0) continue
            if (spec.hq[from]) continue // 进入大本营后不能再移动
            java.util.Arrays.fill(used, false)

            // 公路（含行营斜线）
            for (to in spec.roadNb[from]) {
                val o = pointOwner[to]
                if (o == -1) {
                    count = addMove(res, count, used, from, to)
                } else if (!isAlly(seat, o) && !spec.camp[to]) {
                    count = addMove(res, count, used, from, to)
                }
            }

            if (spec.rail[from]) {
                if (t == JunqiType.GONGBING) {
                    // 工兵：沿铁路网任意转弯
                    val visited = BooleanArray(n)
                    val queue = IntArray(n)
                    var qh = 0
                    var qt = 0
                    visited[from] = true
                    queue[qt++] = from
                    while (qh < qt) {
                        val cur = queue[qh++]
                        for (nb in spec.railNb[cur]) {
                            if (visited[nb]) continue
                            visited[nb] = true
                            val o = pointOwner[nb]
                            if (o == -1) {
                                queue[qt++] = nb
                                count = addMove(res, count, used, from, nb)
                            } else if (!isAlly(seat, o) && !spec.camp[nb]) {
                                count = addMove(res, count, used, from, nb)
                            }
                        }
                    }
                } else {
                    // 其他棋子：沿直线铁路（含弧线）直行，不能拐弯
                    for (li in spec.linesThrough[from]) {
                        val line = spec.railLines[li]
                        var posIdx = -1
                        for (i in line.indices) if (line[i] == from) {
                            posIdx = i
                            break
                        }
                        if (posIdx < 0) continue
                        for (dir in intArrayOf(-1, 1)) {
                            var kk = posIdx + dir
                            while (kk in line.indices) {
                                val to = line[kk]
                                val o = pointOwner[to]
                                if (o == -1) {
                                    count = addMove(res, count, used, from, to)
                                    kk += dir
                                } else {
                                    if (!isAlly(seat, o) && !spec.camp[to]) {
                                        count = addMove(res, count, used, from, to)
                                    }
                                    break
                                }
                            }
                        }
                    }
                }
            }
        }
        return res.copyOf(count)
    }

    fun hasAnyMove(seat: Int): Boolean = generateMoves(seat).isNotEmpty()

    private fun eliminateSeat(seat: Int) {
        if (out[seat]) return
        out[seat] = true
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val pid = seat * JunqiType.SEAT_SIZE + k
            if (pAlive[pid]) {
                val p = pPos[pid]
                if (p >= 0) {
                    if (pieceIdAt[p] == pid) {
                        pointOwner[p] = -1
                        pieceIdAt[p] = -1
                    }
                }
                pAlive[pid] = false
                pPos[pid] = -1
            }
        }
    }

    private fun afterElimination(seat: Int, bySeat: Int, reason: String) {
        eliminateSeat(seat)
        if (winner != -1) return
        if (!teamAlive(teamOf(seat))) {
            winner = bySeat
            winReason = reason
        }
    }

    private fun advanceTurn() {
        if (winner != -1) return
        var t = (turn + 1) % seats
        var guard = 0
        while (guard <= seats) {
            if (!out[t]) {
                if (generateMoves(t).isNotEmpty()) {
                    turn = t
                    return
                }
                // 轮到时无子可动：该家出局
                val by = (t + seats - 1) % seats
                afterElimination(t, by, "对方无子可动")
                if (winner != -1) return
            }
            t = (t + 1) % seats
            guard++
        }
    }

    private fun checkDraw() {
        if (winner != -1) return
        val limit = if (spec.four) 160 else 100
        if (noBattle >= limit) {
            winner = -2
            winReason = "长时间未碰子判和"
        }
    }

    /**
     * 执行一步棋。返回战报事件。
     * 注意：调用方需保证该着法合法（由 generateMoves 产生）。
     */
    fun applyMove(mv: Int): JunqiEvent {
        val from = mv ushr 8
        val to = mv and 255
        val pid = pieceIdAt[from]
        val seat = pOwner[pid]
        val type = pType[pid]
        pMoved[pid] = true
        moveNumber++

        val defPid = pieceIdAt[to]
        if (defPid == -1) {
            pointOwner[from] = -1
            pieceIdAt[from] = -1
            pointOwner[to] = seat
            pieceIdAt[to] = pid
            pPos[pid] = to
            noBattle++
            if (winner == -1) {
                advanceTurn()
                checkDraw()
            }
            return JunqiEvent(seat, type, -1, -1, -1, from, to)
        }

        val dSeat = pOwner[defPid]
        val dType = pType[defPid]
        val outcome = JunqiBattle.resolve(type, dType)
        // 碰子后双方身份公开（存活者亮明，阵亡者记入战报）
        pRevealed[pid] = true
        pRevealed[defPid] = true
        pointOwner[from] = -1
        pieceIdAt[from] = -1
        when (outcome) {
            JunqiBattle.FLAG_CAPTURED -> {
                pAlive[defPid] = false
                pPos[defPid] = -1
                pointOwner[to] = seat
                pieceIdAt[to] = pid
                pPos[pid] = to
                afterElimination(dSeat, seat, "夺旗获胜")
            }
            JunqiBattle.ATTACKER_WINS -> {
                pAlive[defPid] = false
                pPos[defPid] = -1
                pointOwner[to] = seat
                pieceIdAt[to] = pid
                pPos[pid] = to
                if (dType == JunqiType.SILING) revealFlag(dSeat)
            }
            JunqiBattle.DEFENDER_WINS -> {
                pAlive[pid] = false
                pPos[pid] = -1
                if (type == JunqiType.SILING) revealFlag(seat)
            }
            else -> {
                pAlive[pid] = false
                pPos[pid] = -1
                pAlive[defPid] = false
                pPos[defPid] = -1
                pointOwner[to] = -1
                pieceIdAt[to] = -1
                if (type == JunqiType.SILING) revealFlag(seat)
                if (dType == JunqiType.SILING) revealFlag(dSeat)
            }
        }
        noBattle = 0
        if (winner == -1) {
            advanceTurn()
            checkDraw()
        }
        return JunqiEvent(seat, type, dSeat, dType, outcome, from, to)
    }

    fun resign(seat: Int) {
        if (winner != -1) return
        winner = (seat + 1) % seats
        winReason = "对方认输"
    }
}

/** 布阵工具：随机/推荐布阵、合法性校验。 */
object JunqiSetup {
    fun seatPoints(spec: JunqiSpec, seat: Int): IntArray {
        val list = ArrayList<Int>()
        for (i in 0 until spec.count) if (spec.region[i] == seat) list.add(i)
        return list.toIntArray()
    }

    fun isValid(spec: JunqiSpec, seat: Int, positions: IntArray): Boolean {
        val used = BooleanArray(spec.count)
        for (k in 0 until JunqiType.SEAT_SIZE) {
            val p = positions[k]
            if (p < 0 || p >= spec.count) return false
            if (spec.region[p] != seat) return false
            if (spec.camp[p]) return false
            if (used[p]) return false
            used[p] = true
            val t = JunqiType.ROSTER[k]
            if (t == JunqiType.JUNQI && !spec.hq[p]) return false
            if (t == JunqiType.DILEI && spec.lr[p] < 4) return false
            if (t == JunqiType.ZHADAN && spec.lr[p] < 1) return false
        }
        return true
    }

    fun canSwap(spec: JunqiSpec, seat: Int, positions: IntArray, ka: Int, kb: Int): Boolean {
        val copy = positions.copyOf()
        val tmp = copy[ka]; copy[ka] = copy[kb]; copy[kb] = tmp
        return isValid(spec, seat, copy)
    }

    /** 随机生成一套合法布阵；返回 positions[k] = 点位。 */
    fun randomLayout(spec: JunqiSpec, seat: Int, rng: Random, smart: Boolean = false): IntArray {
        val pts = seatPoints(spec, seat)
        val free = pts.filter { !spec.camp[it] }
        val positions = IntArray(JunqiType.SEAT_SIZE) { -1 }
        val used = BooleanArray(spec.count)

        // 军旗：随机放在一个大本营
        val hqPts = free.filter { spec.hq[it] }
        val flagP = hqPts[rng.nextInt(hqPts.size)]
        positions[JunqiType.K_FLAG] = flagP
        used[flagP] = true

        // 地雷：后两排，优先靠近军旗
        val mineCands = free.filter { spec.lr[it] >= 4 && !used[it] }
        val mineOrder = mineCands.sortedByDescending { cand ->
            val d = abs(spec.x[cand] - spec.x[flagP]) + abs(spec.y[cand] - spec.y[flagP])
            -d * 0.8 + rng.nextDouble() * 3.5
        }
        for ((i, k) in JunqiType.MINES.withIndex()) {
            positions[k] = mineOrder[i]
            used[mineOrder[i]] = true
        }

        // 炸弹：不能放第一排，偏中排
        val bombCands = free.filter { spec.lr[it] >= 1 && !used[it] }
        val bombOrder = bombCands.sortedByDescending { cand ->
            -(abs(spec.lr[cand] - 2.5) + abs(spec.lc[cand] - 2.0)) * 0.9 + rng.nextDouble() * 2.6
        }
        for ((i, k) in JunqiType.BOMBS.withIndex()) {
            positions[k] = bombOrder[i]
            used[bombOrder[i]] = true
        }

        // 其余棋子随机填满
        val rest = free.filter { !used[it] }.toMutableList()
        rest.shuffle(rng)
        var ri = 0
        for (k in 0 until JunqiType.SEAT_SIZE) {
            if (positions[k] != -1) continue
            positions[k] = rest[ri++]
        }
        return positions
    }

    /** 推荐阵型（在随机基础上做少量固定偏好，让“推荐阵型”彼此不同）。 */
    fun recommendedLayout(spec: JunqiSpec, seat: Int, variant: Int, rng: Random): IntArray {
        // 以随机布阵为底，按流派把司令/军长等挪到偏好的位置
        val base = randomLayout(spec, seat, rng)
        val pts = seatPoints(spec, seat).filter { !spec.camp[it] }
        fun swapPieces(k1: Int, k2: Int) {
            if (k1 == k2) return
            val tmp = base[k1]; base[k1] = base[k2]; base[k2] = tmp
            if (!isValid(spec, seat, base)) {
                val t2 = base[k1]; base[k1] = base[k2]; base[k2] = t2
            }
        }
        // 把指定棋子挪到某类点位（若互换后合法）
        fun moveKto(k: Int, cand: List<Int>) {
            for (p in cand.shuffled(rng)) {
                val occ = base.indexOf(p)
                if (occ < 0) continue
                if (occ == k) return
                val old = base[k]
                base[k] = p
                base[occ] = old
                if (isValid(spec, seat, base)) return
                base[occ] = p
                base[k] = old
            }
        }
        val front = pts.filter { spec.lr[it] == 0 }
        val mid = pts.filter { spec.lr[it] == 2 || spec.lr[it] == 3 }
        val back = pts.filter { spec.lr[it] == 5 && !spec.hq[it] }
        when (variant % 3) {
            0 -> { // 稳守型：司令、军长靠后
                moveKto(0, back + mid.filter { spec.lc[it] == 2 })
                moveKto(1, mid.filter { spec.lc[it] == 2 } + back)
            }
            1 -> { // 进攻型：大子压前
                moveKto(0, mid)
                moveKto(1, mid + front.filter { spec.lc[it] == 2 })
                moveKto(2, front.filter { spec.lc[it] == 2 })
            }
        }
        if (!isValid(spec, seat, base)) return randomLayout(spec, seat, rng, true)
        return base
    }
}