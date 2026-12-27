package com.loomy.yiqu.ui.frog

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
import com.loomy.yiqu.game.frog.FrogAI
import com.loomy.yiqu.game.frog.FrogRules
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

private val FROG_ACCENT = Color(0xFF2E7D6B)

class FrogController(val level: Int, val lan: LanSession? = null) {
    val mySide: Int = if (lan == null) 0 else lan.mySide
    var board by mutableStateOf(FrogRules.initial())
    var turn by mutableStateOf(0)
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<Int?>(null)
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var lastFrom by mutableStateOf(-1)
    var lastTo by mutableStateOf(-1)

    val ai = FrogAI(level)
    private val undoStack = ArrayDeque<Pair<IntArray, Int>>()

    fun reset() {
        board = FrogRules.initial(); turn = 0; selected = -1; targets = IntArray(0)
        thinking = false; result = null; notice = ""; moveCount = 0; undoStack.clear(); undoCount = 0; aiRequest = 0
        lastFrom = -1; lastTo = -1
    }

    fun tap(i: Int) {
        if (thinking || result != null || turn != mySide || i < 0) return
        if (selected >= 0 && targets.contains(i)) {
            val mv = (selected shl 4) or i
            undoStack.addLast(board to turn)
            undoCount = undoStack.size
            commit(mv, true)
            return
        }
        if (board[i] == mySide + 1) {
            val mm = FrogRules.moves(board, mySide).filter { (it ushr 4) == i }
            if (mm.isEmpty()) {
                notice = "这枚棋子走不动了"
                Juice.invalid()
            }
            selected = i
            targets = mm.map { it and 15 }.toIntArray()
            if (mm.isNotEmpty()) Juice.tap()
            return
        }
        selected = -1; targets = IntArray(0)
    }

    private fun commit(mv: Int, byPlayer: Boolean) {
        selected = -1; targets = IntArray(0)
        lastFrom = mv ushr 4; lastTo = mv and 15
        board = FrogRules.apply(board, mv)
        moveCount++
        notice = ""
        Juice.place()
        val r = FrogRules.result(board, 1 - turn)
        if (r != -1) {
            result = r
            if (r == mySide) Juice.win() else Juice.lose()
            if (byPlayer) lan?.sendMove(mv)
            return
        }
        turn = 1 - turn
        if (byPlayer && lan != null) lan.sendMove(mv)
        if (!byPlayer) return
        if (lan == null && turn == 1) aiRequest++
    }

    /** 联机：接到对方着法。 */
    fun applyRemote(mv: Int) {
        if (result != null || turn == mySide) return
        commit(mv, false)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = mySide
            Juice.win()
        }
        notice = ""
        if (reason.isNotEmpty()) notice = reason
    }

    fun applyAiMove(mv: Int) {
        if (result != null || turn != 1) return
        thinking = false
        commit(mv, false)
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val (b, t) = undoStack.removeLast()
        undoCount = undoStack.size
        board = b; turn = t; result = null; notice = ""; selected = -1; targets = IntArray(0); lastFrom = -1; lastTo = -1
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
private fun FrogBoardView(
    board: IntArray,
    selected: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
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
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val cell = w / 7.6f
                        val ox = (w - cell * 7) / 2f
                        val cy = h / 2f
                        val c = ((p.x - ox) / cell).toInt()
                        if (c in 0..6) onTap(c)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val cell = w / 7.6f
            val ox = (w - cell * 7) / 2f
            val cy = h / 2f
            // 跑道
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color(0xFFEDF7F2), Color(0xFFCFE8DD), Color(0xFFEDF7F2))),
                topLeft = Offset(ox, cy - cell * 0.66f), size = Size(cell * 7, cell * 1.32f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(cell * 0.6f, cell * 0.6f),
            )
            for (i in 0..6) {
                val cx = ox + (i + 0.5f) * cell
                drawCircle(Color(0xFF9CC5B5).copy(alpha = 0.55f), cell * 0.40f, Offset(cx, cy))
                drawCircle(Color(0xFF5E9C87).copy(alpha = 0.6f), cell * 0.40f, Offset(cx, cy), style = Stroke(cell * 0.045f))
                if (i == selected) drawCircle(Color(0xFFFFC93C), cell * 0.46f, Offset(cx, cy), style = Stroke(cell * 0.06f))
                if (targets.contains(i)) drawCircle(Color(0xFF1F8A5B).copy(alpha = 0.85f), cell * 0.13f, Offset(cx, cy))
                val v = board[i]
                if (v != 0) {
                    val r = cell * 0.33f
                    drawCircle(Color.Black.copy(alpha = 0.18f), r, Offset(cx + r * 0.08f, cy + r * 0.1f))
                    if (v == 1) {
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A65), Color(0xFFD2482F)), center = Offset(cx - r * 0.25f, cy - r * 0.3f), radius = r * 1.6f), r, Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.55f), r * 0.25f, Offset(cx - r * 0.28f, cy - r * 0.32f))
                    } else {
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF6D9BE0), Color(0xFF2B3A80)), center = Offset(cx - r * 0.25f, cy - r * 0.3f), radius = r * 1.6f), r, Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.5f), r * 0.25f, Offset(cx - r * 0.28f, cy - r * 0.32f))
                    }
                }
            }
            if (lastFrom >= 0) {
                drawCircle(Color(0xFFFFC93C).copy(alpha = 0.9f), cell * 0.44f, Offset(ox + (lastFrom + 0.5f) * cell, cy), style = Stroke(cell * 0.05f))
            }
            if (lastTo >= 0) {
                drawCircle(Color(0xFFFFC93C).copy(alpha = 0.6f), cell * 0.44f, Offset(ox + (lastTo + 0.5f) * cell, cy), style = Stroke(cell * 0.035f))
            }
        }
    }
}

@Composable
fun FrogScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { FrogController(level, lan) }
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
            delay(320)
            c.ai.chooseMove(snapshot, 1)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.turn == 1) c.applyAiMove(mv)
    }
    val res = c.result
    GameFrame(
        title = "双人跳棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "红" else "蓝"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 传统换位跳 · 你执红（向右）",
        accent = FROG_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFEAF8F2), Color(0xFFD5EFE4), Color(0xFFC1E6D8))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = FROG_ACCENT; statusText = "对局结束 · ${if (res == c.mySide) "你获胜" else if (lan != null) "对手获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.turn == c.mySide -> { dotColor = Color(0xFFD2482F); statusText = "轮到你走棋（${if (c.mySide == 0) "红棋" else "蓝棋"}）" }
                lan != null -> { dotColor = Color(0xFF2B3A80); statusText = "等待对手走棋…" }
                else -> { dotColor = Color(0xFF2B3A80); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            FrogBoardView(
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
                "7 个格子，你执红棋在左端 3 格、电脑执蓝棋在右端 3 格，中间留 1 个空格。每人只能向前：走进紧邻的空格，或隔着一枚棋子（不分敌我）跳两格到空位。先把己方 3 子全部换到对面一端者胜；无路可走则判负。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(FROG_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：随手走一步。"
                    2 -> "初级：会看眼前的两步。"
                    3 -> "中级：能算出几步后的局面。"
                    4 -> "高级：算得很深，容易让你卡死。"
                    else -> "大师：整盘推演，一步走错就再也换不过来。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("提示：两枚红子紧挨着时，后面的可以跳过去；别把棋子挤成一团让自己无路可走。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = FROG_ACCENT, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = FROG_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = FROG_ACCENT, onClick = { c.restart() },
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
                        message = if (res == c.mySide) (if (lan != null) "联机对战 · 对手：${lan.peerName}" else "三枚红棋全部换到了右边，漂亮！")
                        else if (lan != null) "联机对战 · 再来一局翻盘吧！" else "三枚棋子被堵住了，再试一次吧。",
                        accent = FROG_ACCENT, onRestart = { c.restart() }, onHome = onBack,
                    )
                }
            }
        },
    )
}