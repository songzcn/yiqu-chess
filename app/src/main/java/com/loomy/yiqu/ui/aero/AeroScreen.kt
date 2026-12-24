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

/** 色号 0 绿 / 1 蓝 / 2 黄 / 3 红（与 Aero.color(cell)=cell%4 对应）。 */
private val RING_COLORS = arrayOf(Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFFF2B01E), Color(0xFFD84343))

/** 座位名：0 红（左下）→ 1 绿（左上）→ 2 蓝（右上）→ 3 黄（右下）。 */
private val SEAT_NAMES = arrayOf("红方", "绿方", "蓝方", "黄方")

private const val K_PASS = 4   // 无棋可走
private const val K_VOID = 5   // 连续三个 6，本轮作废

/** 四人飞行棋：单机 = 你（红）+ 3 个电脑；联机 = 房主红、客机蓝，绿 / 黄由房主设备上的电脑代打并同步。 */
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

private class AeroGeom(w: Float, h: Float) {
    val side = minOf(w, h)
    val ox = (w - side) / 2f
    val oy = (h - side) / 2f
    val m = side * 0.085f
    val step = (side - 2 * m) / 13f

    /** 绝对格号 0..51 → 中心坐标（相对 w,h）。side 0 顶行左→右，1 右列上→下，2 底行右→左，3 左列下→上。 */
    fun cellCenter(t: Int): Offset {
        val s = t / 13
        val k = t % 13
        val pos = (k + 0.5f) * step
        return when (s) {
            0 -> Offset(ox + m + pos, oy + m)
            1 -> Offset(ox + side - m, oy + m + pos)
            2 -> Offset(ox + side - m - pos, oy + side - m)
            else -> Offset(ox + m, oy + side - m - pos)
        }
    }

    /** 把座位 0 的归一化坐标顺时针旋转 seat × 90° 得到该座位的位置。 */
    private fun seatPoint(seat: Int, fx: Float, fy: Float): Offset {
        var x = fx
        var y = fy
        repeat(seat.coerceIn(0, 3)) { val nx = 1f - y; y = x; x = nx }
        return Offset(ox + x * side, oy + y * side)
    }

    /** 座位 seat 的终点跑道 6 格中心。 */
    fun homeCenter(seat: Int, k: Int): Offset = seatPoint(seat, 0.85f - k * 0.115f, 0.80f)

    /** 座位 seat 的机场中心。 */
    fun dockCenter(seat: Int): Offset = seatPoint(seat, 0.20f, 0.80f)

    /** 到家飞机的小展示位（终点跑道尽头外侧）。 */
    fun finishSpot(seat: Int): Offset = seatPoint(seat, 0.85f - 6.35f * 0.115f, 0.80f)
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
                        if (best >= 0 && bd < (g.step * 0.9f) * (g.step * 0.9f)) onTapPlane(best)
                    }
                },
        ) {
            val g = AeroGeom(size.width, size.height)
            // 底板
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFFFF8EC), Color(0xFFF8EAD0))),
                topLeft = Offset(g.ox, g.oy), size = Size(g.side, g.side),
                cornerRadius = CornerRadius(g.side * 0.06f, g.side * 0.06f),
            )
            // 环形跑道格（四色循环）
            for (t in 0 until 52) {
                val c = g.cellCenter(t)
                val col = RING_COLORS[Aero.color(t)]
                val s = g.step * 0.84f
                drawRoundRect(col.copy(alpha = 0.85f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * 0.25f, s * 0.25f))
                drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * 0.25f, s * 0.25f), style = Stroke(g.step * 0.03f))
            }
            // 四个起飞点标记
            for (seat in 0 until Aero.SEATS) {
                val c = g.cellCenter(Aero.start(seat))
                text.draw(drawContext.canvas.nativeCanvas, "起", c.x, c.y, g.step * 0.5f, android.graphics.Color.argb(235, 255, 255, 255))
            }
            // 四条终点跑道（各座位本色）
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                for (k in 0 until 6) {
                    val c = g.homeCenter(seat, k)
                    val s = g.step * 0.78f
                    drawRoundRect(col.copy(alpha = 0.82f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * 0.25f, s * 0.25f))
                }
            }
            // 机场（待起飞区）
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val c = g.dockCenter(seat)
                val hs = g.step * 0.88f
                drawRoundRect(col.copy(alpha = 0.13f), Offset(c.x - hs, c.y - hs), Size(hs * 2, hs * 2), CornerRadius(g.step * 0.4f, g.step * 0.4f))
                drawRoundRect(col.copy(alpha = 0.55f), Offset(c.x - hs, c.y - hs), Size(hs * 2, hs * 2), CornerRadius(g.step * 0.4f, g.step * 0.4f), style = Stroke(g.step * 0.05f))
            }
            // 飞机
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                for (k in 0 until 4) {
                    val pos = planeOffset(g, planes, seat, k)
                    val active = seat == mySeat && legal.contains(k) && enabled
                    val r = g.step * 0.34f
                    if (active) drawCircle(Color(0xFFFFD54F), r * 1.45f, pos)
                    drawCircle(Color(0xFF5B4636).copy(alpha = 0.35f), r * 1.04f, pos + Offset(0f, r * 0.12f))
                    drawCircle(col, r, pos)
                    drawCircle(Color(0xFF2B2B2B).copy(alpha = 0.55f), r, pos, style = Stroke(g.step * 0.045f))
                    drawCircle(Color.White, r * 0.36f, pos)
                    if (planes[seat * 4 + k] == Aero.FINISH) {
                        drawCircle(Color(0xFFFFD54F), r * 1.15f, pos, style = Stroke(g.step * 0.07f))
                    }
                }
            }
            // 中央：骰子点数
            val cx = g.ox + g.side * 0.5f
            val cy = g.oy + g.side * 0.44f
            if (dice > 0 || awaitingRoll) {
                drawRoundRect(Color(0xFFFFFFFF).copy(alpha = 0.92f), Offset(cx - g.side * 0.075f, cy - g.side * 0.075f), Size(g.side * 0.15f, g.side * 0.15f), CornerRadius(g.side * 0.03f, g.side * 0.03f))
                drawRoundRect(Color(0xFF6B4A2B).copy(alpha = 0.5f), Offset(cx - g.side * 0.075f, cy - g.side * 0.075f), Size(g.side * 0.15f, g.side * 0.15f), CornerRadius(g.side * 0.03f, g.side * 0.03f), style = Stroke(g.side * 0.006f))
                val face = if (awaitingRoll) "?" else "$dice"
                text.draw(drawContext.canvas.nativeCanvas, face, cx, cy, g.side * 0.085f, android.graphics.Color.argb(235, 60, 45, 30))
            }
            text.draw(drawContext.canvas.nativeCanvas, "飞行棋", cx, cy + g.side * 0.13f, g.side * 0.038f, android.graphics.Color.argb(130, 110, 80, 50), serifFont = true)
        }
    }
}

private fun planeOffset(g: AeroGeom, planes: IntArray, seat: Int, k: Int): Offset {
    val p = planes[seat * 4 + k]
    return when {
        p < 0 -> {
            // 机场：2×2 排布
            val c = g.dockCenter(seat)
            val gap = g.step * 0.52f
            c + Offset((k % 2 - 0.5f) * gap, (k / 2 - 0.5f) * gap)
        }
        p < Aero.RING -> {
            val abs = Aero.cell(seat, p)
            val c = g.cellCenter(abs)
            // 同格多架时错开一点
            val idx = seat * 4 + k
            val same = (0 until idx).count { j -> planes[j] in 0 until Aero.RING && Aero.cell(j / 4, planes[j]) == abs }
            c + Offset((same % 2) * g.step * 0.18f, (same / 2) * g.step * 0.18f)
        }
        p < Aero.FINISH -> g.homeCenter(seat, p - Aero.RING)
        else -> {
            val c = g.finishSpot(seat)
            val gap = g.step * 0.30f
            c + Offset((k % 2 - 0.5f) * gap, (k / 2 - 0.5f) * gap)
        }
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
        subtitle = if (lan != null) "联机 · 你执${if (c.mySeat == 0) "红" else "蓝"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 4 人混战 · 你执红（左下角）",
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
                "四人混战：红 → 绿 → 蓝 → 黄 顺时针轮流，每家 4 架飞机。掷出 6 点才能让一架飞机从机场起飞到「起」字格；掷出 6 点后还能再掷一次（连续三个 6 则本轮作废）。落在本色格子上可再向前跳 4 格；落在别家飞机所在格，会把对方撞回机场。跑完一圈进入自家终点跑道，必须刚好走到终点才到家，4 架先到齐者获胜。",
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
