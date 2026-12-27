package com.loomy.yiqu.ui.witstorm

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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.witstorm.WitAI
import com.loomy.yiqu.game.witstorm.WitState
import com.loomy.yiqu.game.witstorm.WitStorm
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.EVENT_LEAVE
import com.loomy.yiqu.ui.common.EVENT_RESTART
import com.loomy.yiqu.ui.common.EVENT_RESIGN
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.LanEventEffect
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.levelLabel
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val WIT_ACCENT = Color(0xFF6B4A8A)

class WitController(val level: Int, val lan: LanSession? = null) {
    val mySide: Int = if (lan == null) 0 else lan.mySide
    val myHand: Int get() = if (mySide == 0) state.hand0 else state.hand1
    var state by mutableStateOf(WitStorm.initial())
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<Int?>(null)
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var lastCell by mutableStateOf(-1)

    val ai = WitAI(level)
    private val undoStack = ArrayDeque<WitState>()

    fun reset() {
        state = WitStorm.initial(); thinking = false; result = null; notice = ""; moveCount = 0
        undoStack.clear(); undoCount = 0; aiRequest = 0; lastCell = -1
    }

    fun tap(cell: Int) {
        if (thinking || result != null || state.turn != mySide) return
        if (cell !in 0..8) return
        if (myHand <= 0) return
        undoStack.addLast(state)
        undoCount = undoStack.size
        commit(cell, mySide)
        if (lan != null && result == null) lan.sendMove(cell)
    }

    /** 联机：接到对方落子。 */
    fun applyRemote(cell: Int) {
        if (result != null || state.turn == mySide || cell !in 0..8) return
        commit(cell, 1 - mySide)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = mySide
            Juice.win()
        }
        notice = ""
    }

    private fun commit(cell: Int, mover: Int) {
        val dead = BooleanArray(1)
        val before = state
        val ns = WitStorm.apply(state, cell, dead)
        lastCell = cell
        moveCount++
        val storm = stormHappened(before, ns)
        if (storm) Juice.capture() else Juice.place()
        state = ns
        notice = if (storm) "风暴！四枚棋子被派往上下左右四格" else ""
        val r = WitStorm.result(ns, mover, dead[0])
        if (r != -1) {
            result = r
            if (r == 2) Juice.pass() else if (r == mySide) Juice.win() else Juice.lose()
            return
        }
        if (lan == null && mover == 0) aiRequest++
    }

    private fun stormHappened(a: WitState, b: WitState): Boolean {
        // 有格子数量减少（4 枚被送走）即视为发生风暴
        for (i in 0 until 9) {
            if (WitStorm.size(a.cells[i]) >= 3 && WitStorm.size(b.cells[i]) < WitStorm.size(a.cells[i])) return true
        }
        // 连锁时也可能落点被清空：只要落点变空而原本叠了 3 枚以上
        return false
    }

    fun applyAiMove(cell: Int) {
        if (lan != null || result != null || state.turn != 1) return
        thinking = false
        commit(cell, 1)
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        state = undoStack.removeLast()
        undoCount = undoStack.size
        result = null; notice = ""; lastCell = -1; thinking = false
    }

    fun resign() {
        if (result == null) {
            if (lan != null) lan.sendResign()
            result = if (lan != null) 1 - mySide else 1
            Juice.lose()
        }
        notice = ""
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }
}

@Composable
private fun WitBoardView(
    state: WitState,
    lastCell: Int,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { p ->
                        val side = minOf(size.width, size.height) / 3.3f
                        val ox = (size.width - side * 3) / 2f
                        val oy = (size.height - side * 3) / 2f
                        val c = ((p.x - ox) / side).toInt()
                        val r = ((p.y - oy) / side).toInt()
                        if (r in 0..2 && c in 0..2) onTap(r * 3 + c)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val side = minOf(w, h) / 3.3f
            val ox = (w - side * 3) / 2f
            val oy = (h - side * 3) / 2f
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF5E3F86), Color(0xFF3F2A63))),
                topLeft = Offset(ox - side * 0.12f, oy - side * 0.12f),
                size = Size(side * 3 + side * 0.24f, side * 3 + side * 0.24f),
                cornerRadius = CornerRadius(side * 0.25f, side * 0.25f),
            )
            for (i in 0..8) {
                val r = i / 3
                val c = i % 3
                val x0 = ox + c * side
                val y0 = oy + r * side
                drawRoundRect(
                    color = Color(0x33FFFFFF),
                    topLeft = Offset(x0 + side * 0.06f, y0 + side * 0.06f),
                    size = Size(side * 0.88f, side * 0.88f),
                    cornerRadius = CornerRadius(side * 0.16f, side * 0.16f),
                )
                if (i == lastCell) {
                    drawRoundRect(
                        color = Color(0xFFFFD54F),
                        topLeft = Offset(x0 + side * 0.06f, y0 + side * 0.06f),
                        size = Size(side * 0.88f, side * 0.88f),
                        cornerRadius = CornerRadius(side * 0.16f, side * 0.16f),
                        style = Stroke(side * 0.04f),
                    )
                }
                val code = state.cells[i]
                val n = WitStorm.size(code)
                if (n == 0) continue
                val cx = x0 + side * 0.5f
                val baseY = y0 + side * 0.72f
                val stackStep = side * 0.115f
                for (k in 0 until n) {
                    val piece = ((code ushr (2 * k)) and 3L).toInt()
                    val cy = baseY - k * stackStep
                    val r0 = side * 0.20f
                    if (piece == 1) {
                        drawCircle(Color(0xFFE85D4A), r0, Offset(cx, cy))
                        drawCircle(Color(0xFFFFE0D6), r0 * 0.34f, Offset(cx, cy))
                    } else {
                        drawCircle(Color(0xFF3E8ED0), r0, Offset(cx, cy))
                        drawCircle(Color(0xFFD9ECFF), r0 * 0.34f, Offset(cx, cy))
                    }
                    drawCircle(Color.Black.copy(alpha = 0.18f), r0, Offset(cx, cy), style = Stroke(side * 0.015f))
                }
            }
        }
    }
}

@Composable
fun WitStormScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { WitController(level, lan) }
    BackHandler { onBack() }
    LanEventEffect(lan) { ev ->
        when (ev) {
            EVENT_RESIGN -> c.peerResigned("对方认输")
            EVENT_LEAVE -> c.peerResigned("对方离开了房间")
            EVENT_RESTART -> c.reset()
            else -> if (ev >= 0) c.applyRemote(ev)
        }
    }
    LaunchedEffect(c.aiRequest) {
        if (lan != null || c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        if (c.state.turn != 1) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.state
        val mv = withContext(Dispatchers.Default) {
            delay(340)
            c.ai.chooseMove(snapshot)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.state.turn == 1) c.applyAiMove(mv)
    }
    val res = c.result
    GameFrame(
        title = "风暴棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "红" else "蓝"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执红 · 12 子全上棋盘即胜",
        accent = WIT_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF3ECFF), Color(0xFFE4D7FA), Color(0xFFD6C4F5))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = WIT_ACCENT; statusText = "对局结束 · ${if (res == 2) "平局" else if (res == c.mySide) "你获胜" else if (lan != null) "对手获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.state.turn == c.mySide -> { dotColor = Color(0xFFE85D4A); statusText = "轮到你落子 · 手中还剩 ${c.myHand} 枚" }
                lan != null -> { dotColor = Color(0xFF3E8ED0); statusText = "等待对手落子… · 对手还剩 ${if (c.mySide == 0) c.state.hand1 else c.state.hand0} 枚" }
                else -> { dotColor = Color(0xFF3E8ED0); statusText = "电脑落子中… · 它手中还剩 ${c.state.hand1} 枚" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            WitBoardView(
                state = c.state, lastCell = c.lastCell,
                enabled = !c.thinking && res == null && c.state.turn == c.mySide && c.myHand > 0,
                onTap = { c.tap(it) }, modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "双方各有 12 枚棋子。轮流把手中一枚棋子放到 3×3 棋盘任意一格（可以叠在已有棋子上）。某格叠满 4 枚立刻引发「风暴」：从上到下取出这 4 枚，依次放到该格的上、右、下、左四格；出界的棋子回到棋主手中。若风暴后又叠满 4 枚则继续连锁。谁先把手中 12 枚全部放上棋盘谁赢。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(WIT_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：随手放，不怎么会算风暴。"
                    2 -> "初级：会看一眼眼前的风暴。"
                    3 -> "中级：懂得用风暴把棋子送到有利位置。"
                    4 -> "高级：算得较深，会借连锁风暴翻盘。"
                    else -> "大师：每一步都算到连锁风暴之后，稍有不慎就会被它清空。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("提示：把棋子叠到第 3 枚就要小心——再放一枚就会刮起风暴，四散的棋子可能回到对手手里。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = WIT_ACCENT, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = WIT_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = WIT_ACCENT, onClick = { c.restart() },
                    modifier = Modifier.weight(1.2f), filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = when {
                            res == 2 -> "平局"
                            res == c.mySide -> "你赢了！"
                            lan != null -> "惜败"
                            else -> "电脑获胜"
                        },
                        message = when {
                            res == 2 -> "双方都放不下了，这局和各。"
                            res == c.mySide -> if (lan != null) "联机对战 · 对手：${lan.peerName}" else "12 枚棋子全部放上了棋盘，你抢在电脑前面完成！"
                            lan != null -> "联机对战 · 再来一局翻盘吧！"
                            else -> "再来一局，用连锁风暴反败为胜吧。"
                        },
                        accent = WIT_ACCENT, onRestart = { c.restart() }, onHome = onBack,
                    )
                }
            }
        },
    )
}