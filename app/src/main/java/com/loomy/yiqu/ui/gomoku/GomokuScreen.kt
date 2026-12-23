package com.loomy.yiqu.ui.gomoku

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.gomoku.GomokuAI
import com.loomy.yiqu.game.gomoku.GomokuRules
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 一局五子棋的状态与流程控制（玩家执黑先行，无禁手自由规则）。 */
class GomokuController(val level: Int) {
    var board by mutableStateOf(IntArray(225))
    var lastMove by mutableStateOf(-1)
    var winCells by mutableStateOf<IntArray?>(null)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<GomokuResult?>(null)
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var blackTurns by mutableStateOf(true)

    val ai = GomokuAI(level)

    /** winner：1 = 黑（玩家），2 = 白（电脑），3 = 和棋 */
    data class GomokuResult(val winner: Int, val reason: String)

    private class Snap(val board: IntArray, val lastMove: Int, val winCells: IntArray?, val moveCount: Int, val blackTurns: Boolean)

    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        board = IntArray(225)
        lastMove = -1
        winCells = null
        thinking = false
        result = null
        notice = ""
        moveCount = 0
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
        blackTurns = true
    }

    fun tap(idx: Int) {
        if (thinking || result != null || !blackTurns) return
        if (idx !in 0 until 225 || board[idx] != 0) return
        undoStack.addLast(Snap(board.copyOf(), lastMove, winCells, moveCount, blackTurns))
        undoCount = undoStack.size
        applyStone(idx, 1)
        if (result == null) aiRequest++
    }

    private fun applyStone(idx: Int, color: Int) {
        val nb = board.copyOf()
        nb[idx] = color
        board = nb
        lastMove = idx
        moveCount++
        blackTurns = color != 1
        if (GomokuRules.isWinAt(nb, idx)) {
            winCells = GomokuRules.winLine(nb, idx)
            result = GomokuResult(color, "五子连珠")
            notice = ""
            return
        }
        if (nb.none { it == 0 }) {
            result = GomokuResult(3, "棋盘已满")
            notice = ""
            return
        }
        notice = ""
    }

    fun applyAiMove(idx: Int) {
        if (result != null || idx < 0 || board[idx] != 0) return
        applyStone(idx, 2)
    }

    fun undo() {
        if (thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        board = s.board
        lastMove = s.lastMove
        winCells = s.winCells
        moveCount = s.moveCount
        blackTurns = s.blackTurns
        result = null
        notice = ""
    }

    fun resign() {
        if (result == null) result = GomokuResult(2, "你选择了认输")
        notice = ""
    }
}

@Composable
fun GomokuScreen(level: Int, onBack: () -> Unit) {
    val c = remember { GomokuController(level) }
    val accent = Color(0xFF8C5A2B)

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        if (c.blackTurns) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.board.copyOf()
        val mv = withContext(Dispatchers.Default) {
            delay(320)
            c.ai.chooseMove(snapshot, 2)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && !c.blackTurns) {
            c.applyAiMove(mv)
        }
    }

    val res = c.result
    GameFrame(
        title = "五子棋",
        subtitle = "难度 ${levelName(level)} · 你执黑先行 · 15×15 无禁手",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF5EFDF), Color(0xFFECE2C8), Color(0xFFE2D4B2))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when (res.winner) {
                        1 -> "对局结束 · 黑方胜"
                        2 -> "对局结束 · 白方胜"
                        else -> "对局结束 · 和棋"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.blackTurns -> { dotColor = Color(0xFF2B2520); statusText = "轮到你落子（黑棋）" }
                else -> { dotColor = Color(0xFFEDE6D8); statusText = "电脑落子中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            GomokuBoardView(
                board = c.board,
                lastMove = c.lastMove,
                winCells = c.winCells,
                enabled = !c.thinking && res == null && c.blackTurns,
                onTap = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("手数 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "你执黑棋先行，电脑执白棋后手。横、竖、斜任意方向先连成 5 子者胜（5 子以上也算胜）。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("小提示", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Text(
                text = "· 活三、冲四要第一时间处理\n· 双三、四三进攻往往能直接取胜\n· 最后一手有圆点标记，连五的棋子会亮起金圈\n· 悔棋一次会同时撤销你和电脑各一手",
                fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 18.sp,
            )
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionButton(
                    text = "悔棋", accent = accent, onClick = { c.undo() },
                    enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "认输", accent = accent, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "重新开始", accent = accent, onClick = { c.reset() },
                    modifier = Modifier.weight(1.2f), filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                val title: String
                val msg: String
                val resAccent: Color
                when (res.winner) {
                    1 -> {
                        title = "黑方胜"
                        msg = "恭喜！你以「${res.reason}」击败了 ${levelName(level)} 难度的电脑。"
                        resAccent = Color(0xFF2B2520)
                    }
                    2 -> {
                        title = "白方胜"
                        msg = if (res.reason == "你选择了认输") "你选择了认输，再来一局找回场子吧。" else "电脑以「${res.reason}」取胜，再试一次吧。"
                        resAccent = Color(0xFF3B5566)
                    }
                    else -> {
                        title = "和棋"
                        msg = "本局和棋：${res.reason}。"
                        resAccent = Palette.InkSoft
                    }
                }
                OverlayScrim {
                    ResultOverlay(visible = true, title = title, message = msg, accent = resAccent, onRestart = { c.reset() }, onHome = onBack)
                }
            }
        },
    )
}