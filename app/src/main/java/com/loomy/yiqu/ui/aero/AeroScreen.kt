package com.loomy.yiqu.ui.aero

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.aero.Aero
import com.loomy.yiqu.game.aero.AeroAI
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.EVENT_LEAVE
import com.loomy.yiqu.ui.common.EVENT_RESTART
import com.loomy.yiqu.ui.common.EVENT_RESIGN
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.LanEventEffect
import com.loomy.yiqu.ui.common.NativeText
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.levelLabel
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlin.random.Random

private val AERO_ACCENT = Color(0xFFC9412F)

/** 色号 0 蓝 / 1 黄 / 2 绿 / 3 红（与 Aero.color(cell)=cell%4 对应；传统飞行棋四色）。 */
private val RING_COLORS = arrayOf(Color(0xFF45BEE0), Color(0xFFF5A623), Color(0xFF8BCB3C), Color(0xFFE8453C))

/** 座位名（传统配色）：0 红（右上）→ 1 蓝（右下）→ 2 黄（左下）→ 3 绿（左上）。 */
private val SEAT_NAMES = arrayOf("红方", "蓝方", "黄方", "绿方")

private const val K_PASS = 4   // 无棋可走
private const val K_VOID = 5   // 连续三个 6，本轮作废

/** 四人飞行棋：单机 = 你（红）+ 3 个电脑；联机 = 房主红、客机黄，蓝 / 绿由房主设备上的电脑代打并同步。 */
class AeroController(val level: Int, val lan: LanSession? = null, seed: Long = System.nanoTime()) {
    val mySeat: Int = if (lan == null) 0 else if (lan.mySide == 0) 0 else 2
    private val oppSeat: Int = if (mySeat == 0) 2 else 0
    private val isHost: Boolean get() = lan == null || lan.mySide == 0

    var planes by mutableStateOf(IntArray(Aero.SEATS * 4) { -1 })
    var turn by mutableStateOf(0)
    var dice by mutableStateOf(0)
    var legal by mutableStateOf(IntArray(0))
    var notice by mutableStateOf("")
    var reason by mutableStateOf("")
    var result by mutableStateOf<Int?>(null)      // 获胜座位 0..3
    var thinking by mutableStateOf(false)
    var aiTick by mutableStateOf(0)
    var awaitingRoll by mutableStateOf(true)
    var lastMoved by mutableStateOf(-1)
    var moveCount by mutableStateOf(0)

    val ai = AeroAI(level, seed)
    private val rng = Random(seed + 17)
    private var sixSeat = -1
    private var sixStreak = 0

    private fun isAiSeat(seat: Int): Boolean = if (lan == null) seat != 0 else seat != mySeat && seat != oppSeat

    fun reset() {
        planes = IntArray(Aero.SEATS * 4) { -1 }
        turn = 0; dice = 0; legal = IntArray(0); notice = ""; reason = ""; result = null
        thinking = false; aiTick = 0; awaitingRoll = true; lastMoved = -1; moveCount = 0
        sixSeat = -1; sixStreak = 0
        if (lan != null && isHost) awaitingRoll = (mySeat == 0)
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }

    private fun sendAction(seat: Int, d: Int, k: Int) {
        lan?.sendMove(seat * 1000 + d * 100 + k)
    }

    // ---------------- 本机玩家掷骰 / 走子 ----------------
    fun rollForPlayer() {
        if (result != null || turn != mySeat || thinking || !awaitingRoll) return
        awaitingRoll = false
        val d = 1 + rng.nextInt(6)
        dice = d
        Juice.tap()
        if (d == 6) {
            if (sixSeat == mySeat) sixStreak++ else { sixSeat = mySeat; sixStreak = 1 }
        } else {
            sixSeat = mySeat; sixStreak = 0
        }
        if (d == 6 && sixStreak >= 3) {
            sixStreak = 0
            notice = "连续掷出三个 6，本轮作废，让给下家"
            sendAction(mySeat, d, K_VOID)
            advance(d, K_VOID, fromAi = false)
            return
        }
        val lg = Aero.legal(planes, mySeat, d)
        if (lg.isEmpty()) {
            notice = "掷出 $d 点，没有飞机可以走 → 让手"
            sendAction(mySeat, d, K_PASS)
            advance(d, K_PASS, fromAi = false)
            return
        }
        legal = lg
        notice = if (d == 6) "掷出 6！可以起飞 / 前进，走完还能再掷一次" else "掷出 $d 点，点一架发光的飞机"
    }

    fun tapPlane(k: Int) {
        if (thinking || result != null || turn != mySeat) return
        if (!legal.contains(k)) {
            notice = "这架飞机现在不能走"
            Juice.invalid()
            return
        }
        doMove(mySeat, k, dice)
        sendAction(mySeat, dice, k)
        if (result == null) advance(dice, k, fromAi = false)
    }

    /** 执行一次移动（各端共用）：返回 false 表示已分出胜负。 */
    private fun doMove(seat: Int, k: Int, d: Int): Boolean {
        val before = planes
        planes = Aero.apply(planes, seat, k, d)
        val captured = (0 until Aero.SEATS * 4).any { it / 4 != seat && before[it] >= 0 && planes[it] < 0 }
        if (captured) Juice.capture() else Juice.place()
        lastMoved = seat * 4 + k
        moveCount++
        legal = IntArray(0)
        val p = planes[seat * 4 + k]
        notice = when {
            p == Aero.FINISH -> "${SEAT_NAMES[seat]} 一架飞机到家了！"
            captured -> "${SEAT_NAMES[seat]} 撞回了对手的飞机"
            else -> "${SEAT_NAMES[seat]} 掷出 $d 点，前进了一架飞机"
        }
        val r = Aero.result(planes)
        if (r != -1) {
            result = r
            reason = "${SEAT_NAMES[r]} 四架飞机全部到家"
            if (r == mySeat) Juice.win() else Juice.lose()
            return false
        }
        return true
    }

    /** 一次行动结束后推进轮次；fromAi=true 时（电脑循环内）不再触发新的 aiTick。 */
    private fun advance(d: Int, kind: Int, fromAi: Boolean) {
        if (result != null) return
        val again = d == 6 && kind != K_VOID
        if (!again) {
            turn = (turn + 1) % Aero.SEATS
            sixSeat = -1; sixStreak = 0
            legal = IntArray(0)
        }
        when {
            turn == mySeat -> awaitingRoll = true
            isAiSeat(turn) && !fromAi -> if (isHost) aiTick++
            else -> { /* 联机时等对方动作 */ }
        }
    }

    // ---------------- 电脑（可能连续多家） ----------------
    suspend fun aiTurn() {
        if (result != null) return
        thinking = true
        delay(380)
        while (result == null && isAiSeat(turn)) {
            val seat = turn
            val d = 1 + rng.nextInt(6)
            dice = d
            if (d == 6) {
                if (sixSeat == seat) sixStreak++ else { sixSeat = seat; sixStreak = 1 }
            } else {
                sixSeat = seat; sixStreak = 0
            }
            if (d == 6 && sixStreak >= 3) {
                sixStreak = 0
                notice = "${SEAT_NAMES[seat]}连续掷出三个 6，本轮作废"
                sendAction(seat, d, K_VOID)
                advance(d, K_VOID, fromAi = true)
                if (isAiSeat(turn)) delay(300)
                continue
            }
            val k = ai.choose(planes, seat, d)
            if (k < 0) {
                notice = "${SEAT_NAMES[seat]} 掷出 $d 点，无棋可走"
                sendAction(seat, d, K_PASS)
                advance(d, K_PASS, fromAi = true)
                if (isAiSeat(turn)) delay(300)
                continue
            }
            delay(280)
            doMove(seat, k, d)
            sendAction(seat, d, k)
            if (result != null) break
            advance(d, k, fromAi = true)
            if (isAiSeat(turn)) delay(320)
        }
        thinking = false
    }

    // ---------------- 联机 ----------
    fun applyRemote(code: Int) {
        if (result != null) return
        val seat = code / 1000
        val rem = code % 1000
        val d = rem / 100
        val k = rem % 100
        if (seat != turn || seat == mySeat) return
        dice = d
        when (k) {
            K_VOID -> notice = "${SEAT_NAMES[seat]}连续掷出三个 6，本轮作废"
            K_PASS -> notice = "${SEAT_NAMES[seat]} 掷出 $d 点，无棋可走 → 让手"
            else -> if (!doMove(seat, k, d)) return
        }
        advance(d, k, fromAi = false)
    }

    fun peerEnded(why: String) {
        if (result == null) {
            result = mySeat
            reason = why
            Juice.win()
        }
        notice = ""
    }

    fun resign() {
        if (result == null) {
            if (lan != null) {
                lan.sendResign()
                result = oppSeat
                reason = "你选择了认输"
            } else {
                result = 1
                reason = "你选择了认输"
            }
            Juice.lose()
        }
        notice = ""
    }
}

private const val GRID = 15

/** Ready 标签与出发小箭头的定位（tp 文本中心，a1/b1 箭头底边两点，apex 箭尖）。 */
private data class AeroReadyMark(val tp: Offset, val a1: Offset, val b1: Offset, val apex: Offset)

/**
 * 传统十字棋盘（15×15 格）：四角 6×6 基地、四条 3 格宽的臂、中央 3×3 四色三角形。
 * 环道 52 格 = 每条臂 13 格（两列各 6 + 肘部 1），与 Aero.cell 的编号一一对应。
 */
private val RING_COL = intArrayOf(
    14, 13, 12, 11, 10, 9, 8, 8, 8, 8, 8, 8, 7, 6, 6, 6, 6, 6, 6, 5, 4, 3, 2, 1, 0, 0,
    0, 1, 2, 3, 4, 5, 6, 6, 6, 6, 6, 6, 7, 8, 8, 8, 8, 8, 8, 9, 10, 11, 12, 13, 14, 14,
)
private val RING_ROW = intArrayOf(
    8, 8, 8, 8, 8, 8, 9, 10, 11, 12, 13, 14, 14, 14, 13, 12, 11, 10, 9, 8, 8, 8, 8, 8, 8, 7,
    6, 6, 6, 6, 6, 6, 5, 4, 3, 2, 1, 0, 0, 0, 1, 2, 3, 4, 5, 6, 6, 6, 6, 6, 6, 7,
)

/** 四条终点跑道：座位 0..3 各 6 格，从外向内。 */
private val LANE_COL = intArrayOf(
    7, 7, 7, 7, 7, 7, 13, 12, 11, 10, 9, 8, 7, 7, 7, 7, 7, 7, 1, 2, 3, 4, 5, 6,
)
private val LANE_ROW = intArrayOf(
    1, 2, 3, 4, 5, 6, 7, 7, 7, 7, 7, 7, 13, 12, 11, 10, 9, 8, 7, 7, 7, 7, 7, 7,
)

/** 四个基地的左上角格坐标：座位 0 红（右上）· 1 蓝（右下）· 2 黄（左下）· 3 绿（左上）。 */
private val BASE_X = floatArrayOf(9f, 9f, 0f, 0f)
private val BASE_Y = floatArrayOf(0f, 9f, 9f, 0f)

private class AeroGeom(w: Float, h: Float) {
    val side = minOf(w, h)
    val ox = (w - side) / 2f
    val oy = (h - side) / 2f
    val frame = side * 0.034f                  // 外框（浅蓝边）厚度
    val step = (side - frame * 2) / GRID

    /** 以格线坐标（0..15，白色盘面范围）定位。 */
    fun pt(x: Float, y: Float): Offset = Offset(ox + frame + x * step, oy + frame + y * step)

    /** 环道格 t 的中心。 */
    fun cellCenter(t: Int): Offset = pt(RING_COL[t] + 0.5f, RING_ROW[t] + 0.5f)

    /** 座位 seat 的终点跑道第 k 格（0 最外 → 5 最内）的中心。 */
    fun laneCenter(seat: Int, k: Int): Offset = pt(LANE_COL[seat * 6 + k] + 0.5f, LANE_ROW[seat * 6 + k] + 0.5f)

    /** 基地中心。 */
    fun dockCenter(seat: Int): Offset = pt(BASE_X[seat] + 3f, BASE_Y[seat] + 3f)

    /** 基地里的 4 个停机位（2×2）。 */
    fun dockSpot(seat: Int, k: Int): Offset {
        val c = dockCenter(seat)
        return c + Offset((k % 2 - 0.5f) * 2.1f * step, (k / 2 - 0.5f) * 2.1f * step)
    }

    /** 已到家飞机的小停机位：聚在基地正中（象征「完成」）。 */
    fun finishSpot(seat: Int, k: Int): Offset {
        val c = dockCenter(seat)
        return c + Offset((k % 2 - 0.5f) * 0.62f * step, (k / 2 - 0.5f) * 0.62f * step)
    }
}

@Composable
private fun AeroBoardView(
    planes: IntArray,
    legal: IntArray,
    dice: Int,
    awaitingRoll: Boolean,
    mySeat: Int,
    enabled: Boolean,
    onTapPlane: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, planes.contentHashCode(), mySeat) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { p ->
                        val g = AeroGeom(size.width.toFloat(), size.height.toFloat())
                        // 点击飞机：取最近的己方飞机，且该飞机在 legal 中
                        var best = -1
                        var bd = Float.MAX_VALUE
                        for (k in 0 until 4) {
                            val pos = planeOffset(g, planes, mySeat, k)
                            val d = (pos.x - p.x) * (pos.x - p.x) + (pos.y - p.y) * (pos.y - p.y)
                            if (d < bd) { bd = d; best = k }
                        }
                        if (best >= 0 && bd < (g.step * 0.95f) * (g.step * 0.95f)) onTapPlane(best)
                    }
                },
        ) {
            val g = AeroGeom(size.width, size.height)
            val s = g.step

            fun tri(a: Offset, b: Offset, c: Offset): Path = Path().apply {
                moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close()
            }

            // ---- 浅蓝外框 + 白色盘面 ----
            drawRoundRect(Color(0xFF54AEE4), Offset(g.ox, g.oy), Size(g.side, g.side), CornerRadius(g.side * 0.045f, g.side * 0.045f))
            drawRoundRect(
                Color(0xFFFDFDF8),
                Offset(g.ox + g.frame, g.oy + g.frame),
                Size(g.side - g.frame * 2, g.side - g.frame * 2),
                CornerRadius(g.side * 0.02f, g.side * 0.02f),
            )

            // ---- 四个基地（彩色方块 + 4 个白色停机位）----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val p0 = g.pt(BASE_X[seat] + 0.35f, BASE_Y[seat] + 0.35f)
                val sz = 6 * s - 0.7f * s
                drawRoundRect(col, p0, Size(sz, sz), CornerRadius(s * 0.42f, s * 0.42f))
                for (k in 0 until 4) {
                    val c = g.dockSpot(seat, k)
                    drawCircle(Color.White, s * 0.74f, c)
                    drawCircle(Color(0xFF8A8A8A).copy(alpha = 0.30f), s * 0.74f, c, style = Stroke(s * 0.045f))
                }
            }

            // ---- 中央风车星（四个本色大箭头指向中心）----
            val cL = g.pt(6f, 6f); val cR = g.pt(9f, 6f); val cB = g.pt(9f, 9f); val cA = g.pt(6f, 9f)
            val mid = g.pt(7.5f, 7.5f)
            drawPath(tri(cL, cR, mid), RING_COLORS[Aero.homeColor(0)])   // 上：红
            drawPath(tri(cR, cB, mid), RING_COLORS[Aero.homeColor(1)])   // 右：蓝
            drawPath(tri(cB, cA, mid), RING_COLORS[Aero.homeColor(2)])   // 下：黄
            drawPath(tri(cA, cL, mid), RING_COLORS[Aero.homeColor(3)])   // 左：绿

            // ---- 四条虚线航线（中央 → 对角，传统装饰）----
            val dash = PathEffect.dashPathEffect(floatArrayOf(s * 0.34f, s * 0.30f))
            val airlineSpec = listOf(
                Triple(0, Offset(6.35f, 6.35f), Offset(1.15f, 1.15f)),   // 红 → 左上（穿绿基地，对比明显）
                Triple(2, Offset(8.65f, 6.35f), Offset(13.85f, 1.15f)),  // 绿 → 右上（穿红基地）
                Triple(1, Offset(6.35f, 8.65f), Offset(1.15f, 13.85f)),  // 蓝 → 左下（穿黄基地）
                Triple(3, Offset(8.65f, 8.65f), Offset(13.85f, 13.85f)), // 黄 → 右下（穿蓝基地）
            )
            for ((seat, a0, b0) in airlineSpec) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val a = g.pt(a0.x, a0.y); val b = g.pt(b0.x, b0.y)
                drawLine(col.copy(alpha = 0.85f), a, b, s * 0.075f, pathEffect = dash, cap = StrokeCap.Round)
                val gp = Offset(a.x + (b.x - a.x) * 0.13f, a.y + (b.y - a.y) * 0.13f)
                text.draw(
                    drawContext.canvas.nativeCanvas, "\u2708", gp.x, gp.y, s * 0.5f,
                    android.graphics.Color.argb(215, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()),
                    serifFont = false, symbolsFont = true,
                )
            }

            // ---- 四条本色终点跑道（贯通臂中线的连续色带 + 白圆）----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                for (k in 0 until 6) {
                    val p0 = g.pt(LANE_COL[seat * 6 + k].toFloat(), LANE_ROW[seat * 6 + k].toFloat())
                    drawRect(col, p0, Size(s, s))
                }
                for (k in 0 until 6) {
                    val c = g.laneCenter(seat, k)
                    drawCircle(Color.White, s * 0.30f, c)
                    drawCircle(Color(0xFF000000).copy(alpha = 0.15f), s * 0.30f, c, style = Stroke(s * 0.03f))
                }
            }

            // ---- 环道 52 格：四色风车拼块 + 白圆（本色圈）；起飞点实心；肘部弯转箭头 ----
            val startSet = IntArray(Aero.SEATS) { Aero.start(it) }.toSet()
            val tipSet = setOf(12, 25, 38, 51)
            for (t in 0 until Aero.RING) {
                val p0 = g.pt(RING_COL[t].toFloat(), RING_ROW[t].toFloat())
                val cx = p0.x + s / 2; val cy = p0.y + s / 2
                val eff = RING_COLORS[Aero.color(t)]
                val isStart = t in startSet
                if (isStart) {
                    drawRect(eff, p0, Size(s, s))
                } else {
                    val corner = listOf(Offset(p0.x, p0.y), Offset(p0.x + s, p0.y), Offset(p0.x + s, p0.y + s), Offset(p0.x, p0.y + s))
                    val ph = t % 4
                    for (k in 0 until 4) drawPath(tri(corner[k], corner[(k + 1) % 4], Offset(cx, cy)), RING_COLORS[(ph + k) % 4])
                }
                val c = Offset(cx, cy)
                if (isStart) {
                    drawCircle(eff, s * 0.37f, c)
                    drawCircle(Color.White, s * 0.37f, c, style = Stroke(s * 0.07f))
                    text.draw(drawContext.canvas.nativeCanvas, "起", cx, cy, s * 0.40f, android.graphics.Color.argb(245, 255, 255, 255))
                } else {
                    drawCircle(Color.White, s * 0.33f, c)
                    drawCircle(eff, s * 0.33f, c, style = Stroke(s * 0.10f))
                    drawCircle(Color(0xFF000000).copy(alpha = 0.12f), s * 0.42f, c, style = Stroke(s * 0.025f))
                }
                if (t in tipSet) {
                    // 弯转箭头：从这里转入自家终点跑道
                    val arcR = s * 0.185f
                    drawArc(
                        Color(0xFF3A3A3A).copy(alpha = 0.85f), startAngle = -90f, sweepAngle = 300f, useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR), size = Size(arcR * 2, arcR * 2),
                        style = Stroke(s * 0.05f, cap = StrokeCap.Round),
                    )
                    val ang = Math.toRadians(215.0)
                    val ax = cx + arcR * kotlin.math.cos(ang).toFloat()
                    val ay = cy + arcR * kotlin.math.sin(ang).toFloat()
                    val tx = -kotlin.math.sin(ang).toFloat(); val ty = kotlin.math.cos(ang).toFloat()
                    val hl = s * 0.13f
                    val head = Path().apply {
                        moveTo(ax + tx * hl, ay + ty * hl)
                        lineTo(ax - ty * hl * 0.55f, ay + tx * hl * 0.55f)
                        lineTo(ax + ty * hl * 0.55f, ay - tx * hl * 0.55f)
                        close()
                    }
                    drawPath(head, Color(0xFF3A3A3A).copy(alpha = 0.85f))
                }
            }

            // ---- Ready 标签 + 出发小箭头 ----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val mark: AeroReadyMark = when (seat) {
                    0 -> AeroReadyMark(g.pt(10.45f, 1.05f), g.pt(9.08f, 0.50f), g.pt(9.42f, 0.28f), g.pt(9.42f, 0.72f))
                    1 -> AeroReadyMark(g.pt(13.55f, 9.98f), g.pt(14.50f, 9.08f), g.pt(14.28f, 9.42f), g.pt(14.72f, 9.42f))
                    2 -> AeroReadyMark(g.pt(4.30f, 14.02f), g.pt(5.92f, 14.50f), g.pt(5.58f, 14.28f), g.pt(5.58f, 14.72f))
                    else -> AeroReadyMark(g.pt(1.45f, 5.05f), g.pt(0.50f, 5.92f), g.pt(0.28f, 5.58f), g.pt(0.72f, 5.58f))
                }
                text.draw(
                    drawContext.canvas.nativeCanvas, "Ready", mark.tp.x, mark.tp.y, s * 0.30f,
                    android.graphics.Color.argb(235, 255, 255, 255), serifFont = false,
                )
                drawPath(tri(mark.apex, mark.a1, mark.b1), col)
            }

            // ---- 飞机 ----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                for (k in 0 until 4) {
                    val idx = seat * 4 + k
                    val pos = planeOffset(g, planes, seat, k)
                    val active = seat == mySeat && legal.contains(k) && enabled
                    val onDock = planes[idx] < 0
                    val home = planes[idx] == Aero.FINISH
                    val r = s * (when { onDock -> 0.46f; home -> 0.26f; else -> 0.285f })
                    if (active) drawCircle(Color(0xFFFFD54F), r * 1.6f, pos)
                    drawCircle(Color(0xFF5B4636).copy(alpha = 0.30f), r * 1.05f, pos + Offset(0f, r * 0.14f))
                    drawCircle(col, r, pos)
                    drawCircle(Color(0xFF2B2B2B).copy(alpha = 0.5f), r, pos, style = Stroke(s * 0.035f))
                    drawCircle(Color.White, r * 0.34f, pos)
                }
            }

            // ---- 中央骰子徽章 ----
            val cc = g.pt(7.5f, 7.5f)
            val half = s * 0.72f
            if (dice > 0 || awaitingRoll) {
                drawRoundRect(Color.White.copy(alpha = 0.95f), Offset(cc.x - half, cc.y - half), Size(half * 2, half * 2), CornerRadius(half * 0.35f, half * 0.35f))
                drawRoundRect(Color(0xFF6B4A2B).copy(alpha = 0.55f), Offset(cc.x - half, cc.y - half), Size(half * 2, half * 2), CornerRadius(half * 0.35f, half * 0.35f), style = Stroke(s * 0.05f))
                val face = if (awaitingRoll) "?" else "$dice"
                text.draw(drawContext.canvas.nativeCanvas, face, cc.x, cc.y, s * 0.9f, android.graphics.Color.argb(235, 60, 45, 30))
            }
        }
    }
}

private fun planeOffset(g: AeroGeom, planes: IntArray, seat: Int, k: Int): Offset {
    val p = planes[seat * 4 + k]
    return when {
        p < 0 -> g.dockSpot(seat, k)
        p < Aero.RING -> {
            val abs = Aero.cell(seat, p)
            val c = g.cellCenter(abs)
            // 同格多架时错开一点
            val idx = seat * 4 + k
            val same = (0 until idx).count { j -> planes[j] in 0 until Aero.RING && Aero.cell(j / 4, planes[j]) == abs }
            c + Offset((same % 2) * g.step * 0.18f, (same / 2) * g.step * 0.18f)
        }
        p < Aero.FINISH -> g.laneCenter(seat, p - Aero.RING)
        else -> g.finishSpot(seat, k)
    }
}

@Composable
fun AeroScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember { AeroController(level, lan) }
    BackHandler { onBack() }

    LanEventEffect(lan) { ev ->
        when (ev) {
            EVENT_RESIGN -> c.peerEnded("对方认输")
            EVENT_LEAVE -> c.peerEnded("对方离开了房间")
            EVENT_RESTART -> c.reset()
            else -> c.applyRemote(ev)
        }
    }

    LaunchedEffect(c.aiTick) {
        if (c.aiTick == 0) return@LaunchedEffect
        c.aiTurn()
    }

    val res = c.result
    val home = IntArray(Aero.SEATS) { s -> (0 until 4).count { c.planes[s * 4 + it] == Aero.FINISH } }
    val dock = IntArray(Aero.SEATS) { s -> (0 until 4).count { c.planes[s * 4 + it] < 0 } }
    val lanTag = if (lan != null) "联机" else "4 人混战"

    GameFrame(
        title = "飞行棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySeat == 0) "红" else "黄"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 4 人混战 · 你执红（右上角）",
        accent = AERO_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFFF3E6), Color(0xFFFFE6CF), Color(0xFFF5D3BA))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = AERO_ACCENT; statusText = "对局结束 · ${if (res == c.mySeat) "你获胜" else if (lan != null) "对手获胜" else "${SEAT_NAMES[res]}（电脑）获胜"}" }
                c.thinking -> { dotColor = RING_COLORS[Aero.homeColor(c.turn)]; statusText = "电脑行动中…（${SEAT_NAMES[c.turn]}）" }
                c.turn == c.mySeat && c.awaitingRoll -> { dotColor = Color(0xFFD84343); statusText = "你的回合 · 点下方「🎲 掷骰子」" }
                c.turn == c.mySeat && c.legal.isNotEmpty() -> { dotColor = Color(0xFFD84343); statusText = "掷出 ${c.dice} 点，请点一架飞机（共 ${c.legal.size} 架可走）" }
                c.turn == c.mySeat && c.dice == 6 -> { dotColor = Color(0xFFD84343); statusText = "掷出 6，再掷一次 · 点「🎲 掷骰子」" }
                else -> { dotColor = RING_COLORS[Aero.homeColor(c.turn)]; statusText = if (lan != null) "等待对手（${SEAT_NAMES[c.turn]}）行动…" else "轮到 ${SEAT_NAMES[c.turn]}…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            AeroBoardView(
                planes = c.planes, legal = c.legal, dice = c.dice, awaitingRoll = c.awaitingRoll, mySeat = c.mySeat,
                enabled = !c.thinking && res == null && c.turn == c.mySeat && c.legal.isNotEmpty(),
                onTapPlane = { c.tapPlane(it) }, modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount + 1} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "四人混战：红 → 蓝 → 黄 → 绿 顺时针轮流，每家 4 架飞机。掷出 6 点才能让一架飞机从机场起飞到「起」字格；掷出 6 点后还能再掷一次（连续三个 6 则本轮作废）。落在本色格子上可再向前跳 4 格；落在别家飞机所在格，会把对方撞回机场。跑完一圈进入自家终点跑道，必须刚好走到终点才到家，4 架先到齐者获胜。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(4.dp))
            val prog = (0 until Aero.SEATS).joinToString("　") { s ->
                val tag = when {
                    s == c.mySeat -> "你"
                    lan != null && s == (if (c.mySeat == 0) 2 else 0) -> "对手"
                    else -> "电脑"
                }
                "${SEAT_NAMES[s]}[$tag] 到家 ${home[s]}/4 · 机场 ${dock[s]}"
            }
            Text(prog, fontSize = 12.sp, color = Palette.InkSoft, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(AERO_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：电脑随手选一架飞机走。"
                    2 -> "初级：会优先起飞和前进。"
                    3 -> "中级：懂得追击、吃掉你的飞机。"
                    4 -> "高级：会算计位置，避开危险格。"
                    else -> "大师：步步为营，几乎不给你可乘之机。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("提示：点下方「🎲 掷骰子」掷出点数，再用金色光环标出的飞机走棋；「起」字格就是你起飞的位置。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionButton(
                    text = "🎲 掷骰子", accent = AERO_ACCENT, onClick = { c.rollForPlayer() },
                    enabled = res == null && !c.thinking && c.turn == c.mySeat && c.awaitingRoll,
                    modifier = Modifier.weight(1.3f), filled = true,
                )
                SmallActionButton(
                    text = "认输", accent = AERO_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重开", accent = AERO_ACCENT, onClick = { c.restart() },
                    modifier = Modifier.weight(1.1f),
                )
            }
        },
        overlay = {
            if (res != null) {
                val title = when {
                    res == c.mySeat -> "你赢了！"
                    lan != null -> "惜败"
                    else -> "${SEAT_NAMES[res]}（电脑）获胜"
                }
                val msg = when {
                    c.reason == "你选择了认输" -> "你选择了认输，再来一局吧。"
                    c.reason == "对方认输" || c.reason == "对方离开了房间" -> "联机对战 · ${c.reason} · 对手：${lan?.peerName ?: "对手"}"
                    res == c.mySeat -> "${c.reason}，厉害！"
                    lan != null -> "联机对战 · ${c.reason} · 再来一局翻盘吧！"
                    else -> "${c.reason}，再来一局吧。"
                }
                OverlayScrim {
                    ResultOverlay(visible = true, title = title, message = msg, accent = AERO_ACCENT, onRestart = { c.restart() }, onHome = onBack)
                }
            }
        },
    )
}
