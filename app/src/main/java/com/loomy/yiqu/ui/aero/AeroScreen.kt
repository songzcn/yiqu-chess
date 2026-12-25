package com.loomy.yiqu.ui.aero

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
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
import com.loomy.yiqu.game.aero.AeroTask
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

/** 色号 0 红 / 1 黄 / 2 蓝 / 3 绿（与 Aero.color(cell)=cell%4 对应；沿行进方向四色循环）。 */
private val RING_COLORS = arrayOf(Color(0xFFE8453C), Color(0xFFF5A623), Color(0xFF45BEE0), Color(0xFF8BCB3C))

/** 座位名（对照参考图）：0 红（右上）→ 1 黄（右下）→ 2 蓝（左下）→ 3 绿（左上）。 */
private val SEAT_NAMES = arrayOf("红方", "黄方", "蓝方", "绿方")

private const val K_PASS = 4   // 无棋可走
private const val K_VOID = 5   // 连续三个 6，本轮作废

/** 四人飞行棋：单机 = 你（红）+ 3 个电脑；联机 = 房主红（右上）、客机蓝（左下对角），黄 / 绿由房主设备上的电脑代打并同步。 */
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
    var shields by mutableStateOf(IntArray(Aero.SEATS))
    var skip by mutableStateOf(IntArray(Aero.SEATS))
    var taskCard by mutableStateOf<String?>(null)

    val ai = AeroAI(level, seed)
    private val rng = Random(seed + 17)
    private var sixSeat = -1
    private var sixStreak = 0

    private fun isAiSeat(seat: Int): Boolean = if (lan == null) seat != 0 else seat != mySeat && seat != oppSeat

    fun reset() {
        planes = IntArray(Aero.SEATS * 4) { -1 }
        turn = 0; dice = 0; legal = IntArray(0); notice = ""; reason = ""; result = null
        thinking = false; aiTick = 0; awaitingRoll = true; lastMoved = -1; moveCount = 0
        shields = IntArray(Aero.SEATS); skip = IntArray(Aero.SEATS); taskCard = null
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
            advance(d, K_VOID, false, fromAi = false)
            return
        }
        val lg = Aero.legal(planes, mySeat, d)
        if (lg.isEmpty()) {
            notice = "掷出 $d 点，没有飞机可以走 → 让手"
            sendAction(mySeat, d, K_PASS)
            advance(d, K_PASS, false, fromAi = false)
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
        val out = doMove(mySeat, k, dice)
        sendAction(mySeat, dice, k)
        if (out != null) advance(dice, k, out.extraRoll, fromAi = false)
    }

    /** 执行一次移动（各端共用，含任务结算）：返回结算结果；已分出胜负时返回 null。 */
    private fun doMove(seat: Int, k: Int, d: Int): Aero.Outcome? {
        val out = Aero.resolve(planes, shields, skip, seat, k, d)
        planes = out.planes
        shields = out.shields
        skip = out.skip
        if (out.capturedCount > 0) Juice.capture() else Juice.place()
        lastMoved = seat * 4 + k
        moveCount++
        legal = IntArray(0)
        val p = out.planes[seat * 4 + k]
        val back = out.events.contains(AeroTask.BACK)
        notice = when {
            p == Aero.FINISH -> "${SEAT_NAMES[seat]} 一架飞机到家了！"
            out.taskCell >= 0 && back -> "${SEAT_NAMES[seat]} 触发「后退 4 步」"
            out.capturedCount > 0 -> "${SEAT_NAMES[seat]} 撞回了对手的飞机！"
            else -> "${SEAT_NAMES[seat]} 掷出 $d 点，前进了一架飞机"
        }
        if (out.protectedCount > 0) notice += "；对手亮出免死令牌，未被撞回"
        if (out.taskCell >= 0) {
            val ev = out.events.firstOrNull() ?: 0
            if (!back) notice += "；触发任务「${AeroTask.NAMES.getOrElse(ev) { "" }}」"
            taskCard = when (ev) {
                AeroTask.ROLL -> "🎲 再掷一次骰子！"
                AeroTask.BACK -> "⏪ 后退 4 步"
                AeroTask.SKIP -> "⏸ 下一回合罚停一局"
                AeroTask.SHIELD -> "🛡 获得免死令牌（被撞时自动抵消，最多持 2 枚）"
                AeroTask.ATTACK -> "⚡ 攻击特权！进度最靠前的敌机被撞退 5 步"
                else -> null
            }
        }
        val r = Aero.result(out.planes)
        if (r != -1) {
            result = r
            reason = "${SEAT_NAMES[r]} 四架飞机全部到家"
            if (r == mySeat) Juice.win() else Juice.lose()
            return null
        }
        return out
    }

    /** 一次行动结束后推进轮次；extraRoll=掷出 6 或触发「再掷」；被罚停的座位自动跳过。 */
    private fun advance(d: Int, kind: Int, extraRoll: Boolean, fromAi: Boolean) {
        if (result != null) return
        val again = (d == 6 || extraRoll) && kind != K_VOID
        if (!again) {
            var n = 0
            while (n < Aero.SEATS) {
                turn = (turn + 1) % Aero.SEATS
                if (skip[turn] == 1) {
                    notice = "${SEAT_NAMES[turn]} 被罚停一局，跳过"
                    skip = skip.copyOf().also { it[turn] = 0 }
                    n++
                } else break
            }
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
                advance(d, K_VOID, false, fromAi = true)
                if (isAiSeat(turn)) delay(300)
                continue
            }
            val k = ai.choose(planes, shields, seat, d)
            if (k < 0) {
                notice = "${SEAT_NAMES[seat]} 掷出 $d 点，无棋可走"
                sendAction(seat, d, K_PASS)
                advance(d, K_PASS, false, fromAi = true)
                if (isAiSeat(turn)) delay(300)
                continue
            }
            delay(280)
            val out = doMove(seat, k, d)
            sendAction(seat, d, k)
            if (out == null) break
            advance(d, k, out.extraRoll, fromAi = true)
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
            else -> {
                val out = doMove(seat, k, d) ?: return
                advance(d, k, out.extraRoll, fromAi = false)
            }
        }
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

private const val GRID = 14

/**
 * 「快乐游戏」方环棋盘（14×14 格）：
 * 环道 52 格沿外沿一圈（含四角），四角 4×4 基地，四条本色终点跑道从边中点直插中央，
 * 中央 2×2 四色象限即四家终点，机械任务格印在环道上。
 */
private val RING_COL = IntArray(Aero.RING) { t ->
    when {
        t <= 13 -> t
        t <= 26 -> 13
        t <= 39 -> 12 - (t - 27)
        else -> 0
    }
}
private val RING_ROW = IntArray(Aero.RING) { t ->
    when {
        t <= 13 -> 0
        t <= 26 -> t - 13
        t <= 39 -> 13
        else -> 12 - (t - 40)
    }
}

/** 四条终点跑道：座位 0..3 各 6 格（第 6 格为中央象限）。 */
private val LANE_COL = intArrayOf(
    7, 7, 7, 7, 7, 7, 12, 11, 10, 9, 8, 7, 7, 7, 7, 7, 6, 1, 2, 3, 4, 5, 6, 6,
)
private val LANE_ROW = intArrayOf(
    1, 2, 3, 4, 5, 6, 7, 7, 7, 7, 7, 7, 12, 11, 10, 9, 8, 7, 7, 7, 7, 7, 7, 7,
)

/** 四个基地的左上角格坐标（4×4）：座位 0 红（右上）· 1 蓝（右下）· 2 黄（左下）· 3 绿（左上）。 */
private val BASE_X = floatArrayOf(9f, 9f, 1f, 1f)
private val BASE_Y = floatArrayOf(1f, 9f, 9f, 1f)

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
        return c + Offset((k % 2 - 0.5f) * 2.0f * step, (k / 2 - 0.5f) * 2.0f * step)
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
    shields: IntArray,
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

            // ---- 四角基地（4×4 彩色块 + 4 个白色停机位 + Ready 标签）----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val p0 = g.pt(BASE_X[seat] + 0.22f, BASE_Y[seat] + 0.22f)
                val sz = 4 * s - 0.44f * s
                drawRoundRect(col, p0, Size(sz, sz), CornerRadius(s * 0.35f, s * 0.35f))
                for (k in 0 until 4) {
                    val c = g.dockSpot(seat, k)
                    drawCircle(Color.White, s * 0.55f, c)
                    drawCircle(Color(0xFF8A8A8A).copy(alpha = 0.30f), s * 0.55f, c, style = Stroke(s * 0.04f))
                }
            }

            // ---- 中央 2×2 四色象限（四家终点）+ 白色 X 分隔 ----
            val quadCol = intArrayOf(7, 6, 7, 6)   // 占位，下面逐座位画
            for (seat in 0 until Aero.SEATS) {
                val (qx, qy) = when (seat) {
                    0 -> 7 to 6   // 红：右上象限
                    1 -> 7 to 7   // 蓝：右下象限
                    2 -> 6 to 7   // 黄：左下象限
                    else -> 6 to 6 // 绿：左上象限
                }
                drawRect(RING_COLORS[Aero.homeColor(seat)], g.pt(qx.toFloat(), qy.toFloat()), Size(s, s))
            }
            drawLine(Color.White, g.pt(6f, 6f), g.pt(8f, 8f), s * 0.10f, cap = StrokeCap.Round)
            drawLine(Color.White, g.pt(8f, 6f), g.pt(6f, 8f), s * 0.10f, cap = StrokeCap.Round)

            // ---- 四条本色终点跑道（边中点直插中央：连续色带 + 白圆）----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                for (k in 0 until 6) {
                    val p0 = g.pt(LANE_COL[seat * 6 + k].toFloat(), LANE_ROW[seat * 6 + k].toFloat())
                    drawRect(col, p0, Size(s, s))
                }
                for (k in 0 until 6) {
                    val c = g.laneCenter(seat, k)
                    drawCircle(Color.White, s * 0.28f, c)
                    drawCircle(Color(0xFF000000).copy(alpha = 0.15f), s * 0.28f, c, style = Stroke(s * 0.028f))
                }
                // 入口箭头：从入口格指向跑道第 1 格
                val e = g.cellCenter(Aero.entry(seat))
                val l0 = g.laneCenter(seat, 0)
                val dx = l0.x - e.x; val dy = l0.y - e.y
                val len = kotlin.math.sqrt(dx * dx + dy * dy)
                if (len > 1f) {
                    val ux = dx / len; val uy = dy / len
                    val a = Offset(e.x + ux * s * 0.42f, e.y + uy * s * 0.42f)
                    val b = Offset(l0.x - ux * s * 0.42f, l0.y - uy * s * 0.42f)
                    drawLine(col.copy(alpha = 0.9f), a, b, s * 0.10f, cap = StrokeCap.Round)
                    val hl = s * 0.20f
                    val head = Path().apply {
                        moveTo(b.x + ux * hl, b.y + uy * hl)
                        lineTo(b.x - uy * hl * 0.6f, b.y + ux * hl * 0.6f)
                        lineTo(b.x + uy * hl * 0.6f, b.y - ux * hl * 0.6f)
                        close()
                    }
                    drawPath(head, col.copy(alpha = 0.9f))
                }
            }

            // ---- 环道 52 格：四色风车拼块 + 白圆（本色圈）；起飞点实心「起」；任务格印字 ----
            val startSet = IntArray(Aero.SEATS) { Aero.start(it) }.toSet()
            val entrySet = IntArray(Aero.SEATS) { Aero.entry(it) }.toSet()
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
                val task = Aero.TASKS[t]
                when {
                    isStart -> {
                        drawCircle(eff, s * 0.37f, c)
                        drawCircle(Color.White, s * 0.37f, c, style = Stroke(s * 0.07f))
                        text.draw(drawContext.canvas.nativeCanvas, "起", cx, cy, s * 0.40f, android.graphics.Color.argb(245, 255, 255, 255))
                    }
                    task != AeroTask.NONE -> {
                        drawCircle(Color.White, s * 0.40f, c)
                        drawCircle(Color(0xFF3A3A3A).copy(alpha = 0.85f), s * 0.40f, c, style = Stroke(s * 0.055f))
                        text.draw(
                            drawContext.canvas.nativeCanvas, AeroTask.SHORT[task], cx, cy, s * 0.30f,
                            android.graphics.Color.argb(240, 60, 48, 34),
                        )
                    }
                    else -> {
                        drawCircle(Color.White, s * 0.33f, c)
                        drawCircle(eff, s * 0.33f, c, style = Stroke(s * 0.10f))
                        drawCircle(Color(0xFF000000).copy(alpha = 0.12f), s * 0.42f, c, style = Stroke(s * 0.025f))
                    }
                }
                if (t in entrySet) {
                    // 弯转箭头：从这里转入自家终点跑道
                    val arcR = s * 0.16f
                    drawArc(
                        Color(0xFF3A3A3A).copy(alpha = 0.85f), startAngle = -90f, sweepAngle = 300f, useCenter = false,
                        topLeft = Offset(cx - arcR, cy - arcR), size = Size(arcR * 2, arcR * 2),
                        style = Stroke(s * 0.05f, cap = StrokeCap.Round),
                    )
                }
            }

            // ---- Ready 标签 + 出发小箭头（从基地指向起飞格）----
            val readySpec = listOf(
                // (seat, 文本位置, 线起点, 线终点=起飞格中心)
                Triple(0, Pair(11.6f, 2.4f), Pair(10.4f, 1.35f) to Pair(9.3f, 0.62f)),
                Triple(1, Pair(11.6f, 11.0f), Pair(12.4f, 10.4f) to Pair(13.42f, 9.15f)),
                Triple(2, Pair(2.4f, 11.6f), Pair(3.6f, 12.4f) to Pair(5.05f, 13.42f)),
                Triple(3, Pair(2.4f, 2.4f), Pair(2.4f, 3.6f) to Pair(1.35f, 5.05f)),
            )
            for ((seat, tpos, seg) in readySpec) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val (a0, b0) = seg
                val a = g.pt(a0.first, a0.second); val b = g.pt(b0.first, b0.second)
                drawLine(col, a, b, s * 0.11f, cap = StrokeCap.Round)
                val dx = b.x - a.x; val dy = b.y - a.y
                val len = kotlin.math.sqrt(dx * dx + dy * dy)
                val ux = dx / len; val uy = dy / len
                val hl = s * 0.20f
                val head = Path().apply {
                    moveTo(b.x + ux * hl, b.y + uy * hl)
                    lineTo(b.x - uy * hl * 0.6f, b.y + ux * hl * 0.6f)
                    lineTo(b.x + uy * hl * 0.6f, b.y - ux * hl * 0.6f)
                    close()
                }
                drawPath(head, col)
                val tp = g.pt(tpos.first, tpos.second)
                text.draw(
                    drawContext.canvas.nativeCanvas, "Ready", tp.x, tp.y, s * 0.26f,
                    android.graphics.Color.argb(235, 255, 255, 255), serifFont = false,
                )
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
                    val r = s * (when { onDock -> 0.44f; home -> 0.24f; else -> 0.285f })
                    if (active) drawCircle(Color(0xFFFFD54F), r * 1.6f, pos)
                    drawCircle(Color(0xFF5B4636).copy(alpha = 0.30f), r * 1.05f, pos + Offset(0f, r * 0.14f))
                    drawCircle(col, r, pos)
                    drawCircle(Color(0xFF2B2B2B).copy(alpha = 0.5f), r, pos, style = Stroke(s * 0.035f))
                    drawCircle(Color.White, r * 0.34f, pos)
                }
            }

            // ---- 免死令牌角标（基地左上角小圆标 × n）----
            for (seat in 0 until Aero.SEATS) {
                val n = shields[seat]
                if (n <= 0) continue
                val c = g.pt(BASE_X[seat] + 0.62f, BASE_Y[seat] + 0.62f)
                drawCircle(Color(0xFFFFD54F), s * 0.42f, c)
                drawCircle(Color(0xFF8A6A1F), s * 0.42f, c, style = Stroke(s * 0.045f))
                text.draw(drawContext.canvas.nativeCanvas, "⛨", c.x, c.y, s * 0.40f, android.graphics.Color.argb(235, 90, 62, 10), serifFont = false, symbolsFont = true)
                if (n > 1) {
                    val c2 = c + Offset(s * 0.52f, -s * 0.30f)
                    drawCircle(Color(0xFFFFD54F), s * 0.26f, c2)
                    text.draw(drawContext.canvas.nativeCanvas, "2", c2.x, c2.y, s * 0.28f, android.graphics.Color.argb(235, 90, 62, 10))
                }
            }

            // ---- 中央骰子徽章 ----
            val cc = g.pt(7f, 7f)
            val half = s * 0.66f
            if (dice > 0 || awaitingRoll) {
                drawRoundRect(Color.White.copy(alpha = 0.96f), Offset(cc.x - half, cc.y - half), Size(half * 2, half * 2), CornerRadius(half * 0.35f, half * 0.35f))
                drawRoundRect(Color(0xFF6B4A2B).copy(alpha = 0.55f), Offset(cc.x - half, cc.y - half), Size(half * 2, half * 2), CornerRadius(half * 0.35f, half * 0.35f), style = Stroke(s * 0.05f))
                val face = if (awaitingRoll) "?" else "$dice"
                text.draw(drawContext.canvas.nativeCanvas, face, cc.x, cc.y, s * 0.85f, android.graphics.Color.argb(235, 60, 45, 30))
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
    LaunchedEffect(c.taskCard) {
        if (c.taskCard == null) return@LaunchedEffect
        delay(1700)
        c.taskCard = null
    }

    val res = c.result
    val home = IntArray(Aero.SEATS) { s -> (0 until 4).count { c.planes[s * 4 + it] == Aero.FINISH } }
    val dock = IntArray(Aero.SEATS) { s -> (0 until 4).count { c.planes[s * 4 + it] < 0 } }
    val lanTag = if (lan != null) "联机" else "4 人混战"

    GameFrame(
        title = "飞行棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySeat == 0) "红" else "蓝"} · 对手 ${lan.peerName}"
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
                planes = c.planes, legal = c.legal, dice = c.dice, awaitingRoll = c.awaitingRoll, mySeat = c.mySeat, shields = c.shields,
                enabled = !c.thinking && res == null && c.turn == c.mySeat && c.legal.isNotEmpty(),
                onTapPlane = { c.tapPlane(it) }, modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount + 1} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "四人混战：红 → 黄 → 蓝 → 绿 顺时针轮流，每家 4 架飞机。掷出 6 点才能从机场起飞；掷 6 再掷一次（三连 6 本轮作废）；落在本色格跳 4 格；落点有敌机则撞回机场；跑完一圈走本色终点跑道，刚好走到中央才算到家，4 架先到齐者胜。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "任务格（落上即触发）：🎲 再掷一次 · ⏪ 后退 4 步 · ⏸ 罚停一局 · 🛡 免死令牌（被撞自动抵消，最多 2 枚）· ⚡ 攻击特权（领先的敌机后退 5 步）。",
                fontSize = 12.sp, color = AERO_ACCENT, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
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
            if (c.taskCard != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        Modifier
                            .padding(top = 90.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFFFFFFFF).copy(alpha = 0.97f))
                            .border(2.dp, AERO_ACCENT.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("任务", fontSize = 11.sp, color = AERO_ACCENT, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(c.taskCard ?: "", fontSize = 15.sp, color = Palette.Ink, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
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
