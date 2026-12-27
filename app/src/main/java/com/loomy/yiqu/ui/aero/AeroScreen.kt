package com.loomy.yiqu.ui.aero

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.loomy.yiqu.ui.common.YText as Text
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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

/** 色号 0 红 / 1 黄 / 2 蓝 / 3 绿（与 Aero.color(cell)=cell%4 对应，沿行进方向循环）。 */
private val RING_COLORS = arrayOf(Color(0xFFE8453C), Color(0xFFF5A623), Color(0xFF45BEE0), Color(0xFF8BCB3C))

/** 座位名（对照标准盘）：0 红（左上）→ 1 黄（右上）→ 2 蓝（右下）→ 3 绿（左下）。 */
private val SEAT_NAMES = arrayOf("红方", "黄方", "蓝方", "绿方")

private const val K_PASS = 4   // 无棋可走
private const val K_VOID = 5   // 连续三个 6，本轮作废

/** 四人飞行棋：单机 = 你（红）+ 3 个电脑；联机 = 房主红（左上）、客机蓝（右下对角），黄 / 绿由房主设备上的电脑代打并同步。 */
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
        val moved = doMove(mySeat, k, dice)
        sendAction(mySeat, dice, k)
        if (moved) advance(dice, k, fromAi = false)
    }

    /** 执行一次移动（各端共用）：返回 false 表示已分出胜负。 */
    private fun doMove(seat: Int, k: Int, d: Int): Boolean {
        val out = Aero.resolve(planes, seat, k, d)
        planes = out.planes
        if (out.capturedCount > 0) Juice.capture() else Juice.place()
        lastMoved = seat * 4 + k
        moveCount++
        legal = IntArray(0)
        val p = out.planes[seat * 4 + k]
        notice = when {
            p == Aero.FINISH -> "${SEAT_NAMES[seat]} 一架飞机到家了！"
            out.capturedCount > 0 -> "${SEAT_NAMES[seat]} 撞回了对手的飞机！"
            else -> "${SEAT_NAMES[seat]} 掷出 $d 点，前进了一架飞机"
        }
        val r = Aero.result(out.planes)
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
            val moved = doMove(seat, k, d)
            sendAction(seat, d, k)
            if (!moved) break
            advance(d, k, fromAi = true)
            if (isAiSeat(turn)) delay(320)
        }
        thinking = false
    }

    // ---------------- 联机 ----------------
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

// =====================================================================================
// 标准棋盘几何（17×17 格）
//   四角 4×4 基地 · 四条本色终点跑道（入口格 → 6 格跑道 → 中央终点圈）· 中央 3×3 四色风车星
//   环道 52 格 = 右上象限 13 格基本形顺时针旋转 90° 三次（编号 0..51）
// =====================================================================================
private const val GRID = 17

/** 右上象限 13 格（row to col）：从黄色跑道口 (0,8) 顺时针绕黄色基地到蓝色跑道口之前。 */
private val Q1: List<Pair<Int, Int>> = listOf(
    0 to 8, 0 to 9, 0 to 10, 0 to 11,
    1 to 11, 2 to 11, 3 to 12,
    4 to 12, 4 to 13, 4 to 14,
    5 to 15, 6 to 15, 7 to 16,
)

/** 顺时针旋转 90°：(row, col) → (col, 16 − row)。 */
private fun rotRC(r: Int, c: Int, k: Int): Pair<Int, Int> {
    var a = r; var b = c
    repeat(k) { val t = a; a = b; b = 16 - t }
    return a to b
}

/** 环道 52 格：格号 → (row, col)。 */
private val RING_RC: List<Pair<Int, Int>> = (0..3).flatMap { k -> Q1.map { (r, c) -> rotRC(r, c, k) } }
private val RING_ROW = IntArray(Aero.RING) { RING_RC[it].first }
private val RING_COL = IntArray(Aero.RING) { RING_RC[it].second }

/** 终点跑道第 k 格（0 最外 → 5 最内）的 (row, col)：红左臂 / 黄上臂 / 蓝右臂 / 绿下臂。 */
private fun laneRC(seat: Int, k: Int): Pair<Int, Int> = when (seat) {
    0 -> 8 to (1 + k)
    1 -> (1 + k) to 8
    2 -> 8 to (15 - k)
    else -> (15 - k) to 8
}

/** 中央四色风车星里的四个「终点圈」：(row, col)。红左 · 黄上 · 蓝右 · 绿下。 */
private val FINISH_RC = arrayOf(8 to 7, 7 to 8, 8 to 9, 9 to 8)

/** 四角基地的左上角格：红（左上）· 黄（右上）· 蓝（右下）· 绿（左下）。 */
private val BASE_R = intArrayOf(0, 0, 13, 13)
private val BASE_C = intArrayOf(0, 13, 13, 0)

/** 双三角「飞机场/起飞标记」（2×2 块，标准盘右上象限）：(col,row) 坐标的多边形。 */
private val BLOCK_GREEN = listOf(11f to 5f, 13f to 5f, 11f to 7f)    // 左上三角
private val BLOCK_RED = listOf(13f to 5f, 13f to 7f, 11f to 7f)      // 右下三角
private val BLOCK_GREEN_ICON = 11.67f to 5.67f
private val BLOCK_RED_ICON = 12.33f to 6.33f

/** 方向箭头的位置（右上象限，标准盘上为红色 ↓）。 */
private val ARROW_POS = 13.4f to 6.6f
private val ARROW_GLYPHS = arrayOf("\u2193", "\u2190", "\u2191", "\u2192")   // ↓ ← ↑ →

/** 把 (col,row) 顺时针旋转 k·90°（与 rotRC 同构：(x,y) → (16−y, x)）。 */
private fun rotXY(x: Float, y: Float, k: Int): Pair<Float, Float> {
    var a = x; var b = y
    repeat(k) { val t = a; a = 16f - b; b = t }
    return a to b
}

private class AeroGeom(w: Float, h: Float) {
    val side = minOf(w, h)
    val ox = (w - side) / 2f
    val oy = (h - side) / 2f
    val frame = side * 0.030f
    val step = (side - frame * 2) / GRID

    /** 以格线坐标定位（x = 列，y = 行，0..17）。 */
    fun pt(x: Float, y: Float): Offset = Offset(ox + frame + x * step, oy + frame + y * step)

    fun cellCenter(row: Int, col: Int): Offset = pt(col + 0.5f, row + 0.5f)

    fun ringCenter(t: Int): Offset = cellCenter(RING_ROW[t], RING_COL[t])

    fun laneCenter(seat: Int, k: Int): Offset {
        val (r, c) = laneRC(seat, k)
        return cellCenter(r, c)
    }

    /** 基地中心（4×4 块中心）。 */
    fun dockCenter(seat: Int): Offset = pt(BASE_C[seat] + 2f, BASE_R[seat] + 2f)

    /** 基地里的 4 个停机位（2×2）。 */
    fun dockSpot(seat: Int, k: Int): Offset {
        val c = dockCenter(seat)
        val dx = if (k % 2 == 0) -1f else 1f
        val dy = if (k / 2 == 0) -1f else 1f
        return c + Offset(dx * step * 0.95f, dy * step * 0.95f)
    }

    /** 已到家飞机的小停机位：聚在基地正中。 */
    fun finishSpot(seat: Int, k: Int): Offset {
        val c = dockCenter(seat)
        return c + Offset((k % 2 - 0.5f) * 0.62f * step, (k / 2 - 0.5f) * 0.62f * step)
    }

    /** 中央终点圈中心。 */
    fun finishCircle(seat: Int): Offset {
        val (r, c) = FINISH_RC[seat]
        return cellCenter(r, c)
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

            fun colInt(c: Color): Int = android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())

            // ---- 蓝色外框 + 白色盘面 ----
            drawRoundRect(Color(0xFF4FA9E0), Offset(g.ox, g.oy), Size(g.side, g.side), CornerRadius(g.side * 0.04f, g.side * 0.04f))
            drawRoundRect(
                Color.White,
                Offset(g.ox + g.frame, g.oy + g.frame),
                Size(g.side - g.frame * 2, g.side - g.frame * 2),
                CornerRadius(g.side * 0.02f, g.side * 0.02f),
            )

            // ---- 四角 4×4 基地：彩色方块 + 2×2 白色停机圆（内含本色飞机）----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                val p0 = g.pt(BASE_C[seat] + 0.10f, BASE_R[seat] + 0.10f)
                val sz = 4 * s - 0.20f * s
                drawRoundRect(col, p0, Size(sz, sz), CornerRadius(s * 0.22f, s * 0.22f))
                for (k in 0 until 4) {
                    val c = g.dockSpot(seat, k)
                    drawCircle(Color.White, s * 0.80f, c)
                    text.draw(drawContext.canvas.nativeCanvas, "\u2708", c.x, c.y, s * 0.85f, colInt(col), serifFont = false, symbolsFont = true)
                }
            }

            // ---- 四条本色终点跑道（连续色带 + 白圆）----
            for (seat in 0 until Aero.SEATS) {
                val col = RING_COLORS[Aero.homeColor(seat)]
                for (k in 0 until 6) {
                    val (r, c) = laneRC(seat, k)
                    drawRect(col, g.pt(c.toFloat(), r.toFloat()), Size(s, s))
                }
                for (k in 0 until 6) {
                    val c0 = g.laneCenter(seat, k)
                    drawCircle(Color.White, s * 0.33f, c0)
                    drawCircle(Color(0xFF000000).copy(alpha = 0.14f), s * 0.33f, c0, style = Stroke(s * 0.028f))
                }
            }

            // ---- 中央 3×3 四色风车星（上黄 · 右蓝 · 下绿 · 左红）+ 四个终点圈 ----
            val cBL = g.pt(7f, 7f); val cBR = g.pt(10f, 7f); val cTR = g.pt(10f, 10f); val cTL = g.pt(7f, 10f)
            // pt(x=col, y=row)：上=row7（cBL..cBR），下=row10（cTL..cTR）
            val mid = g.pt(8.5f, 8.5f)
            drawPath(tri(cBL, cBR, mid), RING_COLORS[1])   // 上：黄
            drawPath(tri(cBR, cTR, mid), RING_COLORS[2])   // 右：蓝
            drawPath(tri(cTR, cTL, mid), RING_COLORS[3])   // 下：绿
            drawPath(tri(cTL, cBL, mid), RING_COLORS[0])   // 左：红
            for (seat in 0 until Aero.SEATS) {
                val c0 = g.finishCircle(seat)
                drawCircle(Color.White, s * 0.34f, c0)
                drawCircle(Color(0xFF000000).copy(alpha = 0.2f), s * 0.34f, c0, style = Stroke(s * 0.03f))
            }

            // ---- 环道 52 格 ----
            val startOf = IntArray(Aero.SEATS) { Aero.start(it) }
            val mouthOf = IntArray(Aero.SEATS) { Aero.entry(it) }
            for (t in 0 until Aero.RING) {
                val r = RING_ROW[t]; val c = RING_COL[t]
                val p0 = g.pt(c.toFloat(), r.toFloat())
                val seatAtMouth = (0 until Aero.SEATS).firstOrNull { mouthOf[it] == t }
                val seatAtStart = (0 until Aero.SEATS).firstOrNull { startOf[it] == t }
                val col = if (seatAtMouth != null) RING_COLORS[Aero.homeColor(seatAtMouth)] else RING_COLORS[Aero.color(t)]
                drawRect(col, p0, Size(s, s))
                val cx = p0.x + s / 2; val cy = p0.y + s / 2
                val cO = Offset(cx, cy)
                when {
                    seatAtStart != null -> {
                        // 起飞点：白圈 + 「起」
                        drawCircle(Color.White, s * 0.36f, cO)
                        drawCircle(col, s * 0.36f, cO, style = Stroke(s * 0.06f))
                        text.draw(drawContext.canvas.nativeCanvas, "起", cx, cy, s * 0.40f, colInt(col))
                    }
                    seatAtMouth != null -> {
                        // 跑道口：白圆 + 指向跑道的箭头
                        drawCircle(Color.White, s * 0.36f, cO)
                        val glyph = when (seatAtMouth) { 0 -> "\u2192"; 1 -> "\u2193"; 2 -> "\u2190"; else -> "\u2191" }
                        text.draw(drawContext.canvas.nativeCanvas, glyph, cx, cy, s * 0.44f, colInt(col), serifFont = false, symbolsFont = true)
                    }
                    else -> {
                        drawCircle(Color.White, s * 0.32f, cO)
                        drawCircle(Color(0xFF000000).copy(alpha = 0.14f), s * 0.32f, cO, style = Stroke(s * 0.025f))
                    }
                }
            }

            // ---- 四个双三角「起飞标记」块（2×2，绿 / 红三角 + 白色飞机圆）----
            for (k in 0..3) {
                val gTri = BLOCK_GREEN.map { (x, y) -> rotXY(x, y, k).let { (a, b) -> g.pt(a, b) } }
                val rTri = BLOCK_RED.map { (x, y) -> rotXY(x, y, k).let { (a, b) -> g.pt(a, b) } }
                drawPath(tri(gTri[0], gTri[1], gTri[2]), RING_COLORS[3])
                drawPath(tri(rTri[0], rTri[1], rTri[2]), RING_COLORS[0])
                val gi = rotXY(BLOCK_GREEN_ICON.first, BLOCK_GREEN_ICON.second, k).let { (a, b) -> g.pt(a, b) }
                val ri = rotXY(BLOCK_RED_ICON.first, BLOCK_RED_ICON.second, k).let { (a, b) -> g.pt(a, b) }
                drawCircle(Color.White, s * 0.46f, gi)
                text.draw(drawContext.canvas.nativeCanvas, "\u2708", gi.x, gi.y, s * 0.52f, colInt(RING_COLORS[3]), serifFont = false, symbolsFont = true)
                drawCircle(Color.White, s * 0.46f, ri)
                text.draw(drawContext.canvas.nativeCanvas, "\u2708", ri.x, ri.y, s * 0.52f, colInt(RING_COLORS[0]), serifFont = false, symbolsFont = true)
            }

            // ---- 四枚行进方向箭头（右上为 ↓，顺时针旋转）----
            for (k in 0..3) {
                val (ax, ay) = rotXY(ARROW_POS.first, ARROW_POS.second, k)
                val p = g.pt(ax, ay)
                text.draw(drawContext.canvas.nativeCanvas, ARROW_GLYPHS[k], p.x, p.y, s * 0.62f, android.graphics.Color.argb(235, 200, 50, 40), serifFont = false, symbolsFont = true)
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

            // ---- 中央骰子徽章 ----
            val cc = g.pt(8.5f, 8.5f)
            val half = s * 0.72f
            if (dice > 0 || awaitingRoll) {
                drawRoundRect(Color.White.copy(alpha = 0.96f), Offset(cc.x - half, cc.y - half), Size(half * 2, half * 2), CornerRadius(half * 0.35f, half * 0.35f))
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
            val c = g.ringCenter(abs)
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
            else -> if (ev >= 0) c.applyRemote(ev)
        }
    }

    LaunchedEffect(c.aiTick) {
        if (c.aiTick == 0) return@LaunchedEffect
        c.aiTurn()
    }

    val res = c.result
    val dock = (0 until Aero.SEATS).map { s -> (0 until 4).count { c.planes[s * 4 + it] < 0 } }
    val home = (0 until Aero.SEATS).map { s -> (0 until 4).count { c.planes[s * 4 + it] == Aero.FINISH } }

    GameFrame(
        title = "飞行棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySeat == 0) "红" else "蓝"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 经典标准盘 · 你执红（左上基地）",
        accent = AERO_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF2F8FD), Color(0xFFE4F1FA), Color(0xFFD3E7F5))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = AERO_ACCENT; statusText = "对局结束" }
                c.turn == c.mySeat && c.awaitingRoll -> { dotColor = Color(0xFFD84343); statusText = "你的回合 · 点下方「🎲 掷骰子」" }
                c.turn == c.mySeat -> { dotColor = Color(0xFFD84343); statusText = "掷出 ${c.dice} 点，点一架发光的飞机" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑行动中…（${SEAT_NAMES[c.turn]}）" }
                else -> { dotColor = Color(0xFF33302B); statusText = "等待对手行动…（${SEAT_NAMES[c.turn]}）" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            AeroBoardView(
                planes = c.planes, legal = c.legal, dice = c.dice, awaitingRoll = c.awaitingRoll, mySeat = c.mySeat,
                enabled = res == null && !c.thinking && c.turn == c.mySeat && !c.awaitingRoll,
                onTapPlane = { k -> c.tapPlane(k) },
                modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount + 1} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "四人混战：红 → 黄 → 蓝 → 绿 顺时针轮流，每家 4 架飞机。掷 6 起飞；掷 6 再掷一次（三连 6 作废）；落到本色格跳 4 格；落点有敌机就把它撞回机场；绕完一圈从自家「跑道口」转入本色跑道，刚好走到中央终点才到家，4 架先到齐者胜。",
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
            Text("提示：点下方「🎲 掷骰子」掷出点数，再用金色光环标出的飞机走棋；「起」字格就是你的起飞点，箭头格是跑道口。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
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
/** 供单元测试校验棋盘几何（环道相邻 / 不重叠等）。 */
object AeroBoardLayout {
    fun ringCells(): List<Pair<Int, Int>> = RING_RC            // (row, col)
    fun laneCell(seat: Int, k: Int): Pair<Int, Int> = laneRC(seat, k)
    fun finishCircle(seat: Int): Pair<Int, Int> = FINISH_RC[seat]
    fun baseTopLeft(seat: Int): Pair<Int, Int> = BASE_R[seat] to BASE_C[seat]
}
