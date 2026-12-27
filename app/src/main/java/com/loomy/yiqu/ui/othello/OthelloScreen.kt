package com.loomy.yiqu.ui.othello

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.othello.Othello
import com.loomy.yiqu.game.othello.OthelloAI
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

private val OTH_ACCENT = Color(0xFF2F6F5E)

class OthelloController(val level: Int, val lan: LanSession? = null) {
    /** 本地玩家执色：单机 = 黑(1)；联机房主执黑，客机执白。 */
    val myColor: Int = if (lan == null) 1 else if (lan.mySide == 0) 1 else 2
    var board by mutableStateOf(Othello.initial())
    var turn by mutableStateOf(1)          // 1 = 黑方（先手），2 = 白方
    var lastMove by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<String?>(null)   // null = 进行中
    var winner by mutableStateOf(0)                // 1 玩家，2 电脑，3 平局
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var passNotice by mutableStateOf(0)

    val ai = OthelloAI(level)

    private class Snap(val board: IntArray, val turn: Int, val lastMove: Int, val moveCount: Int, val winner: Int)
    private val undoStack = ArrayDeque<Snap>()

    val playerMoves: IntArray get() = if (turn == myColor && result == null) Othello.moves(board, myColor) else IntArray(0)

    fun reset() {
        board = Othello.initial()
        turn = 1; lastMove = -1; thinking = false
        result = null; winner = 0; notice = ""; moveCount = 0
        undoStack.clear(); undoCount = 0; aiRequest = 0
    }

    fun tap(pos: Int) {
        if (thinking || result != null || turn != myColor) return
        if (pos < 0 || pos >= 64) return
        if (!Othello.moves(board, myColor).contains(pos)) {
            notice = "这里不能落子：必须夹住对方的棋子"
            Juice.invalid()
            return
        }
        undoStack.addLast(Snap(board, turn, lastMove, moveCount, winner))
        undoCount = undoStack.size
        commit(pos, myColor)
        if (lan != null && result == null && turn != myColor) lan.sendMove(pos)
    }

    /** 联机：接到对方落子。 */
    fun applyRemote(pos: Int) {
        if (result != null || turn == myColor || pos < 0 || pos >= 64) return
        if (!Othello.moves(board, turn).contains(pos)) return
        commit(pos, turn)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            winner = myColor
            result = reason
            Juice.win()
        }
        notice = ""
    }

    private fun commit(pos: Int, side: Int) {
        val nb = Othello.apply(board, side, pos)
        board = nb
        lastMove = pos
        moveCount++
        notice = ""
        if (Othello.count(nb, 1) > Othello.count(nb, 2)) Juice.place() else Juice.capture()
        val opp = 3 - side
        val myNext = Othello.moves(nb, opp)
        val otherNext = Othello.moves(nb, side)
        if (myNext.isEmpty() && otherNext.isEmpty()) {
            finish(nb)
            return
        }
        if (myNext.isEmpty()) {
            notice = if (lan != null) (if (opp == 1) "黑棋" else "白棋") + "无子可下，让手"
            else (if (opp == 1) "你" else "电脑") + "无子可下，让手"
            Juice.pass()
            turn = side   // 对方不能下 → 自己继续下
            passNotice++
            if (lan == null && side == 2) aiRequest++
            return
        }
        turn = opp
        if (lan == null && turn == 2) aiRequest++
    }

    private fun finish(b: IntArray) {
        val a = Othello.count(b, 1)
        val c = Othello.count(b, 2)
        winner = if (a > c) 1 else if (c > a) 2 else 3
        result = "黑 $a : 白 $c"
        if (winner == 1) Juice.win() else if (winner == 2) Juice.lose() else Juice.pass()
    }

    fun applyAiMove(pos: Int) {
        if (lan != null || result != null || turn != 2) return
        thinking = false
        commit(pos, 2)
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        board = s.board; turn = 1; lastMove = s.lastMove; moveCount = s.moveCount
        result = null; winner = 0; notice = ""; thinking = false
    }

    fun resign() {
        if (result == null) {
            if (lan != null) lan.sendResign()
            winner = 3 - myColor; result = "你选择了认输"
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
private fun OthelloBoardView(
    board: IntArray,
    moves: IntArray,
    lastMove: Int,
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
                        val side = minOf(size.width, size.height)
                        val cell = side / 8.24f
                        val ox = (size.width - cell * 8) / 2f
                        val oy = (size.height - cell * 8) / 2f
                        val c = ((p.x - ox) / cell).toInt()
                        val r = ((p.y - oy) / cell).toInt()
                        if (r in 0..7 && c in 0..7) onTap(r * 8 + c)
                    }
                },
        ) {
            drawOthelloBoard(size.width, size.height, board, moves, lastMove)
        }
    }
}

private fun DrawScope.drawOthelloBoard(w: Float, h: Float, board: IntArray, moves: IntArray, lastMove: Int) {
    val cell = minOf(w, h) / 8.24f
    val ox = (w - cell * 8) / 2f
    val oy = (h - cell * 8) / 2f
    val pad = cell * 0.14f
    val radius = CornerRadius(cell * 0.35f, cell * 0.35f)
    // 木质外框
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFE2B778), Color(0xFFB98245))),
        topLeft = Offset(ox - pad, oy - pad),
        size = Size(cell * 8 + pad * 2, cell * 8 + pad * 2),
        cornerRadius = radius,
    )
    drawRoundRect(
        color = Color(0xFF6B4A26).copy(alpha = 0.65f),
        topLeft = Offset(ox - pad, oy - pad),
        size = Size(cell * 8 + pad * 2, cell * 8 + pad * 2),
        cornerRadius = radius, style = Stroke(cell * 0.05f),
    )
    // 绿色棋盘
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFF2F7A5E), Color(0xFF1E5640))),
        topLeft = Offset(ox, oy), size = Size(cell * 8, cell * 8),
        cornerRadius = CornerRadius(cell * 0.08f, cell * 0.08f),
    )
    // 格线
    val line = Color(0xFF0F3324).copy(alpha = 0.75f)
    for (i in 0..8) {
        drawLine(line, Offset(ox + i * cell, oy), Offset(ox + i * cell, oy + 8 * cell), cell * 0.03f)
        drawLine(line, Offset(ox, oy + i * cell), Offset(ox + 8 * cell, oy + i * cell), cell * 0.03f)
    }
    // 星位
    for ((r, c) in listOf(2 to 2, 2 to 6, 6 to 2, 6 to 6)) {
        drawCircle(Color(0xFF0F3324).copy(alpha = 0.8f), cell * 0.075f, Offset(ox + (c + 0.5f) * cell, oy + (r + 0.5f) * cell))
    }
    // 可落点提示
    for (p in moves) {
        val cx = ox + (p % 8 + 0.5f) * cell
        val cy = oy + (p / 8 + 0.5f) * cell
        drawCircle(Color(0xFFFFD86B).copy(alpha = 0.55f), cell * 0.13f, Offset(cx, cy))
    }
    // 棋子
    for (i in 0 until 64) {
        val v = board[i]
        if (v == 0) continue
        val cx = ox + (i % 8 + 0.5f) * cell
        val cy = oy + (i / 8 + 0.5f) * cell
        val r = cell * 0.40f
        // 阴影
        drawCircle(Color.Black.copy(alpha = 0.25f), r, Offset(cx + r * 0.08f, cy + r * 0.12f))
        if (v == 1) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFF5A5A5A), Color(0xFF141414)), center = Offset(cx - r * 0.3f, cy - r * 0.3f), radius = r * 1.6f), r, Offset(cx, cy))
        } else {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFCDD3D6)), center = Offset(cx - r * 0.3f, cy - r * 0.3f), radius = r * 1.6f), r, Offset(cx, cy))
            drawCircle(Color(0xFF9AA3A8).copy(alpha = 0.6f), r, Offset(cx, cy), style = Stroke(cell * 0.025f))
        }
    }
    // 最后一手标记
    if (lastMove in 0..63 && board[lastMove] != 0) {
        drawCircle(Color(0xFFFFD86B), cell * 0.095f, Offset(ox + (lastMove % 8 + 0.5f) * cell, oy + (lastMove / 8 + 0.5f) * cell))
    }
}

@Composable
fun OthelloScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { OthelloController(level, lan) }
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
        if (c.turn != 2) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.board.copyOf()
        val mv = withContext(Dispatchers.Default) {
            delay(320)
            c.ai.chooseMove(snapshot, 2)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.turn == 2) c.applyAiMove(mv)
    }

    val res = c.result
    val black = Othello.count(c.board, 1)
    val white = Othello.count(c.board, 2)

    GameFrame(
        title = "黑白棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.myColor == 1) "黑" else "白"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执黑先行 · 8×8 奥赛罗",
        accent = OTH_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFEAF6EF), Color(0xFFDCEEE4), Color(0xFFCBE4D6))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = OTH_ACCENT; statusText = "对局结束 · ${if (c.winner == c.myColor) "你获胜" else if (c.winner == 3) "平局" else if (lan != null) "对手获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF222222); statusText = "电脑思考中…" }
                c.turn == c.myColor -> { dotColor = Color(0xFF222222); statusText = "轮到你落子（${if (c.myColor == 1) "黑" else "白"}棋）· 可下 ${c.playerMoves.size} 处" }
                lan != null -> { dotColor = Color(0xFFEEEEEE); statusText = "等待对手落子…（${if (c.myColor == 1) "白" else "黑"}棋）" }
                else -> { dotColor = Color(0xFFEEEEEE); statusText = "电脑落子中…（白棋）" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            OthelloBoardView(
                board = c.board,
                moves = c.playerMoves,
                lastMove = c.lastMove,
                enabled = !c.thinking && res == null && c.turn == c.myColor,
                onTap = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(Color(0xFF1A1A1A), androidx.compose.foundation.shape.CircleShape))
                Spacer(Modifier.width(5.dp))
                Text("你 $black", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.size(14.dp).background(Color(0xFFF2F4F5), androidx.compose.foundation.shape.CircleShape))
                Spacer(Modifier.width(5.dp))
                Text("电脑 $white", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "在任意空格落子，落点与己方棋子之间（横、竖、斜）被夹住的所有对方棋子都会翻成己方颜色。无处可下则让手，双方都无子可下时棋子多者胜。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(OTH_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：随手翻子，常把角让给你。"
                    2 -> "初级：会翻会吃，但常贪小失大。"
                    3 -> "中级：懂得抢角与稳定子，需要认真下。"
                    4 -> "高级：算得较深，位置感很好。"
                    else -> "大师：深算全盘，稍一失误就会被翻盘。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("提示：四个角最稳、角旁的 X 位最险；前期别贪多子，保持「行动力」更重要。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = OTH_ACCENT, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = OTH_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = OTH_ACCENT, onClick = { c.restart() },
                    modifier = Modifier.weight(1.2f), filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                val title = when {
                    c.winner == c.myColor -> "你赢了！"
                    c.winner == 3 -> "平局"
                    lan != null -> "惜败"
                    else -> "电脑获胜"
                }
                val msg = when {
                    res.contains("认输") || res.contains("离开") -> if (c.winner == c.myColor) "联机对战 · ${res} · 对手：${lan?.peerName ?: "对手"}" else "你选择了认输，再来一局吧。"
                    c.winner == 3 -> "${res}（黑 : 白）· 旗鼓相当！"
                    else -> "${res}（黑 : 白）· 再来一局？"
                }
                OverlayScrim {
                    ResultOverlay(visible = true, title = title, message = msg, accent = OTH_ACCENT, onRestart = { c.restart() }, onHome = onBack)
                }
            }
        },
    )
}