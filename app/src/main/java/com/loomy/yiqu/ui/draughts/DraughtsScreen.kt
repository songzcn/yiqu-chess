package com.loomy.yiqu.ui.draughts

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
import com.loomy.yiqu.game.draughts.DMove
import com.loomy.yiqu.game.draughts.Draughts
import com.loomy.yiqu.game.draughts.DraughtsAI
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val DR_ACCENT = Color(0xFF394A8C)

class DraughtsController(val level: Int, val lan: LanSession? = null) {
    val mySide: Int = if (lan == null) 0 else lan.mySide
    var board by mutableStateOf(Draughts.initial())
    var turn by mutableStateOf(0)
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var pending by mutableStateOf(listOf<DMove>())
    var lastFrom by mutableStateOf(-1)
    var lastTo by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<Int?>(null)
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)

    val ai = DraughtsAI(level)
    private class Snap(val board: IntArray, val lastFrom: Int, val lastTo: Int, val moveCount: Int)
    private val undoStack = ArrayDeque<Snap>()

    val playerCaptures: Boolean get() = turn == mySide && result == null && Draughts.moves(board, mySide).any { it.caps.isNotEmpty() }

    fun reset() {
        board = Draughts.initial(); turn = 0; selected = -1; targets = IntArray(0); pending = emptyList()
        lastFrom = -1; lastTo = -1; thinking = false; result = null; notice = ""; moveCount = 0
        undoStack.clear(); undoCount = 0; aiRequest = 0
    }

    fun tap(sq: Int) {
        if (thinking || result != null || turn != mySide || sq < 0) return
        val v = board[sq]
        val own = if (mySide == 0) v > 0 else v < 0
        if (selected >= 0 && targets.contains(sq)) {
            val hit = pending.filter { it.hops[0] == sq }
            if (hit.isNotEmpty()) {
                val m = hit.first()
                val idx = if (lan != null) Draughts.moves(board, mySide).indexOfFirst { it.from == m.from && it.hops.contentEquals(m.hops) } else -1
                undoStack.addLast(Snap(board, lastFrom, lastTo, moveCount))
                undoCount = undoStack.size
                selected = -1; targets = IntArray(0); pending = emptyList()
                commit(m, mySide)
                if (lan != null && result == null && idx >= 0) lan.sendMove(idx)
                return
            }
        }
        if (own) {
            val mm = Draughts.moves(board, mySide).filter { it.from == sq }
            if (mm.isEmpty()) {
                notice = if (Draughts.moves(board, mySide).any { it.caps.isNotEmpty() }) "有吃子机会时必须吃子！" else "这枚棋子无路可走"
                Juice.invalid()
                selected = -1; targets = IntArray(0); pending = emptyList()
                return
            }
            selected = sq
            pending = mm
            targets = mm.map { it.hops[0] }.distinct().toIntArray()
            Juice.tap()
            return
        }
        selected = -1; targets = IntArray(0); pending = emptyList()
    }

    /** 联机：接到对方着法（着法在该方合法着列表中的序号）。 */
    fun applyRemote(idx: Int) {
        if (result != null || turn == mySide) return
        val m = Draughts.moves(board, 1 - mySide).getOrNull(idx) ?: return
        commit(m, 1 - mySide)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = mySide
            Juice.win()
        }
        notice = ""
    }

    private fun commit(m: DMove, side: Int) {
        val before = board
        val nb = if (side == 0) Draughts.apply(board, 0, m) else Draughts.apply(board, 1, m)
        val captured = m.caps.size
        if (captured > 0) Juice.capture() else Juice.place()
        board = nb
        lastFrom = m.from
        lastTo = m.hops[m.hops.size - 1]
        moveCount++
        notice = ""
        if (side == mySide) {
            notice = if (captured > 0) "吃掉 $captured 子！" else ""
            val hp = m.hops.size
            if (hp >= 2 && (nb[lastTo] == Draughts.PK || nb[lastTo] == Draughts.AK)) notice = "连跳 $hp 步并升王！"
        }
        val r = Draughts.result(nb, 1 - side)
        if (r != -1) {
            result = r
            if (r == mySide) Juice.win() else Juice.lose()
            return
        }
        turn = 1 - side
        if (lan == null && side == 0) aiRequest++
    }

    fun applyAiMove(m: DMove) {
        if (lan != null || result != null || turn != 1) return
        thinking = false
        commit(m, 1)
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        board = s.board; turn = 0; lastFrom = s.lastFrom; lastTo = s.lastTo; moveCount = s.moveCount
        result = null; notice = ""; selected = -1; targets = IntArray(0); pending = emptyList()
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
private fun DraughtsBoardView(
    board: IntArray,
    selected: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { p ->
                        val side = minOf(size.width, size.height)
                        val cell = side / 10.6f
                        val ox = (size.width - cell * 10) / 2f
                        val oy = (size.height - cell * 10) / 2f
                        val c = ((p.x - ox) / cell).toInt()
                        val r = ((p.y - oy) / cell).toInt()
                        if (r in 0..9 && c in 0..9) onTap(r * 10 + c)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val cell = minOf(w, h) / 10.6f
            val ox = (w - cell * 10) / 2f
            val oy = (h - cell * 10) / 2f
            // 木质边框
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFF2DCB2), Color(0xFFD7B27E))),
                topLeft = Offset(ox - cell * 0.30f, oy - cell * 0.30f),
                size = Size(cell * 10.6f, cell * 10.6f),
                cornerRadius = CornerRadius(cell * 0.3f, cell * 0.3f),
            )
            for (r in 0..9) for (c in 0..9) {
                val i = r * 10 + c
                val x0 = ox + c * cell
                val y0 = oy + r * cell
                if (Draughts.playable(i)) {
                    drawRect(Color(0xFF6E4A2A), Offset(x0, y0), Size(cell, cell))
                    if (i == selected) drawRect(Color(0xFFFFCF40).copy(alpha = 0.55f), Offset(x0, y0), Size(cell, cell))
                    if (i == lastFrom || i == lastTo) drawRect(Color(0xFFE8B44A).copy(alpha = 0.45f), Offset(x0, y0), Size(cell, cell))
                    if (targets.contains(i)) drawCircle(Color(0xFF35C46B).copy(alpha = 0.85f), cell * 0.14f, Offset(x0 + cell / 2, y0 + cell / 2))
                    val v = board[i]
                    if (v != 0) {
                        val cx = x0 + cell / 2
                        val cy = y0 + cell / 2
                        val rad = cell * 0.40f
                        drawCircle(Color.Black.copy(alpha = 0.25f), rad, Offset(cx + rad * 0.08f, cy + rad * 0.10f))
                        if (v > 0) {
                            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF7E8), Color(0xFFE4D5B8)), center = Offset(cx - rad * 0.3f, cy - rad * 0.3f), radius = rad * 1.7f), rad, Offset(cx, cy))
                            drawCircle(Color(0xFF9C7B4D).copy(alpha = 0.8f), rad, Offset(cx, cy), style = Stroke(cell * 0.03f))
                        } else {
                            drawCircle(Brush.radialGradient(listOf(Color(0xFF4A5A6E), Color(0xFF202B3A)), center = Offset(cx - rad * 0.3f, cy - rad * 0.3f), radius = rad * 1.7f), rad, Offset(cx, cy))
                            drawCircle(Color(0xFF0D1620).copy(alpha = 0.8f), rad, Offset(cx, cy), style = Stroke(cell * 0.03f))
                        }
                        if (v == 2 || v == -2) {
                            text.draw(drawContext.canvas.nativeCanvas, "王", cx, cy, cell * 0.44f, if (v > 0) android.graphics.Color.rgb(140, 100, 40) else android.graphics.Color.rgb(240, 200, 90))
                        }
                    }
                } else {
                    drawRect(if ((r + c) % 2 == 0) Color(0xFFF6E8CB) else Color(0xFFEAD7B4), Offset(x0, y0), Size(cell, cell))
                }
            }
            // 棋盘细线
            for (k in 0..10) {
                drawLine(Color(0x33111111), Offset(ox + k * cell, oy), Offset(ox + k * cell, oy + 10 * cell), cell * 0.012f)
                drawLine(Color(0x33111111), Offset(ox, oy + k * cell), Offset(ox + 10 * cell, oy + k * cell), cell * 0.012f)
            }
        }
    }
}

@Composable
fun DraughtsScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { DraughtsController(level, lan) }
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
        if (c.turn != 1) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.board.copyOf()
        val mv = withContext(Dispatchers.Default) {
            delay(340)
            c.ai.choose(snapshot, 1)
        }
        c.thinking = false
        if (mv != null && c.result == null && c.turn == 1) c.applyAiMove(mv)
    }
    val res = c.result
    GameFrame(
        title = "国际跳棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "白" else "黑"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执白（下方）· 10×10 必须吃子",
        accent = DR_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF4EFE4), Color(0xFFE8DEC8), Color(0xFFD9CBAE))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = DR_ACCENT; statusText = "对局结束 · ${if (res == c.mySide) "你获胜" else if (lan != null) "对手获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.turn == c.mySide -> { dotColor = Color(0xFFF0E6D0); statusText = if (c.playerCaptures) "轮到你走棋 · 有吃子机会，必须吃！" else "轮到你走棋（${if (c.mySide == 0) "白棋" else "黑棋"}）" }
                lan != null -> { dotColor = Color(0xFF202B3A); statusText = "等待对手走棋…" }
                else -> { dotColor = Color(0xFF202B3A); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            DraughtsBoardView(
                board = c.board, selected = c.selected, targets = c.targets,
                lastFrom = c.lastFrom, lastTo = c.lastTo,
                enabled = !c.thinking && res == null && c.turn == c.mySide,
                onTap = { c.tap(it) }, modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "10×10 深色格，每方 20 枚棋子。兵每次只能斜向前走一步；遇到可吃的子必须吃（可以向前、向后跳吃，并要连续吃到底，吃多为优）。兵走到对方底线升为「王」，王可以沿斜线任意距离行走、隔空吃子。吃光对方棋子或让对方无子可动即获胜。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(DR_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：随手跳一步，常漏吃你的子。"
                    2 -> "初级：会吃子，但不擅长连吃。"
                    3 -> "中级：懂得以子换子，防守不漏。"
                    4 -> "高级：算得较深，会用强制吃子设局。"
                    else -> "大师：深算多步，攻守兼备，很难占到便宜。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("提示：兵尽量成对并肩推进；不要把自己的兵送给对方连吃；升王之后威力倍增。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = DR_ACCENT, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = DR_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = DR_ACCENT, onClick = { c.restart() },
                    modifier = Modifier.weight(1.2f), filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = if (res == c.mySide) "你赢了！" else if (lan != null) "惜败" else "电脑获胜",
                        message = if (res == c.mySide) (if (lan != null) "联机对战 · 对手：${lan.peerName}" else "漂亮！国际跳棋这一局你赢了。")
                        else if (lan != null) "联机对战 · 再来一局翻盘吧！" else "再来一局，试试连吃升王！",
                        accent = DR_ACCENT, onRestart = { c.restart() }, onHome = onBack,
                    )
                }
            }
        },
    )
}