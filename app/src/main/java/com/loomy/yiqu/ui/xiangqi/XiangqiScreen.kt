package com.loomy.yiqu.ui.xiangqi

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.xiangqi.XiangqiAI
import com.loomy.yiqu.game.xiangqi.XiangqiNotation
import com.loomy.yiqu.game.xiangqi.XiangqiRules
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 一局中国象棋的状态与流程控制。 */
class XiangqiController(val level: Int) {
    var board by mutableStateOf(XiangqiRules.initialBoard())
    var side by mutableStateOf(XiangqiRules.RED)
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var lastMove by mutableStateOf(0)
    var checkedKing by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<XqResult?>(null)
    var notice by mutableStateOf("")
    var moveLog by mutableStateOf(listOf<String>())
    var redLost by mutableStateOf(listOf<Int>())
    var blackLost by mutableStateOf(listOf<Int>())
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)

    val ai = XiangqiAI(level)

    data class XqResult(val winner: Int, val reason: String)

    private class Snap(
        val board: IntArray, val side: Int, val lastMove: Int, val logSize: Int,
        val redLost: List<Int>, val blackLost: List<Int>, val noCapture: Int, val keys: List<Long>,
        val notice: String, val moveCount: Int, val checkedKing: Int,
    )

    private var noCapture = 0
    private var keys: List<Long> = listOf(XiangqiRules.positionKey(board, side))
    private val undoStack = ArrayDeque<Snap>()

    private fun snapshot() = Snap(
        board.copyOf(), side, lastMove, moveLog.size, redLost, blackLost, noCapture, keys, notice, moveCount, checkedKing
    )

    fun reset() {
        board = XiangqiRules.initialBoard()
        side = XiangqiRules.RED
        selected = -1
        targets = IntArray(0)
        lastMove = 0
        checkedKing = -1
        thinking = false
        result = null
        notice = ""
        moveLog = emptyList()
        redLost = emptyList()
        blackLost = emptyList()
        moveCount = 0
        noCapture = 0
        keys = listOf(XiangqiRules.positionKey(board, side))
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
    }

    /** 玩家点击棋盘。 */
    fun tap(idx: Int) {
        if (thinking || result != null || side != XiangqiRules.RED) return
        if (selected >= 0 && targets.contains(idx)) {
            val mv = XiangqiRules.encode(selected, idx)
            undoStack.addLast(snapshot())
            undoCount = undoStack.size
            selected = -1
            targets = IntArray(0)
            applyMove(mv)
            if (result == null) aiRequest++ // 轮到电脑
            return
        }
        val code = board[idx]
        if (code != 0 && XiangqiRules.sideOf(code) == XiangqiRules.RED) {
            selected = idx
            val buf = IntArray(256)
            val scratch = IntArray(256)
            val n = XiangqiRules.genLegal(board, XiangqiRules.RED, buf, scratch)
            val t = ArrayList<Int>()
            for (i in 0 until n) {
                val mv = buf[i]
                if (XiangqiRules.fromOf(mv) == idx) t.add(XiangqiRules.toOf(mv))
            }
            targets = t.toIntArray()
        } else {
            selected = -1
            targets = IntArray(0)
        }
    }

    fun applyMove(mv: Int) {
        val mover = side
        val notation = XiangqiNotation.moveToChinese(board, mv)
        val to = XiangqiRules.toOf(mv)
        val victim = board[to]
        val nb = board.copyOf()
        XiangqiRules.makeMove(nb, mv)
        board = nb
        lastMove = mv
        moveLog = moveLog + ((if (mover == XiangqiRules.RED) "红 " else "黑 ") + notation)
        if (victim != 0) {
            if (mover == XiangqiRules.RED) blackLost = blackLost + victim else redLost = redLost + victim
            noCapture = 0
        } else {
            noCapture++
        }
        moveCount++
        side = 1 - mover
        keys = keys + XiangqiRules.positionKey(nb, side)
        val opp = side
        if (!XiangqiRules.hasLegalMove(nb, opp)) {
            val reason = if (XiangqiRules.inCheck(nb, opp)) "绝杀" else "困毙"
            checkedKing = if (reason == "绝杀") XiangqiRules.findKing(nb, opp) else -1
            notice = ""
            result = XqResult(mover, reason)
            return
        }
        if (XiangqiRules.inCheck(nb, opp)) {
            checkedKing = XiangqiRules.findKing(nb, opp)
            notice = "将军！"
        } else {
            checkedKing = -1
            notice = ""
        }
        if (noCapture >= 120) {
            result = XqResult(2, "连续 60 回合未吃子")
            return
        }
        val lastKey = keys.last()
        if (keys.count { it == lastKey } >= 3) {
            result = XqResult(2, "同一局面出现三次")
        }
    }

    fun undo() {
        if (thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        board = s.board
        side = s.side
        lastMove = s.lastMove
        moveLog = moveLog.take(s.logSize)
        redLost = s.redLost
        blackLost = s.blackLost
        noCapture = s.noCapture
        keys = s.keys
        notice = s.notice
        moveCount = s.moveCount
        checkedKing = s.checkedKing
        result = null
        selected = -1
        targets = IntArray(0)
    }

    fun resign() {
        if (result == null) {
            result = XqResult(XiangqiRules.BLACK, "你选择了认输")
            selected = -1
            targets = IntArray(0)
        }
    }
}

private val XQ_RED_GLYPHS = arrayOf("帅", "仕", "相", "马", "车", "炮", "兵")
private val XQ_BLACK_GLYPHS = arrayOf("将", "士", "象", "马", "车", "炮", "卒")

fun xqGlyph(code: Int): String =
    if (XiangqiRules.sideOf(code) == XiangqiRules.RED) XQ_RED_GLYPHS[XiangqiRules.kindOf(code)] else XQ_BLACK_GLYPHS[XiangqiRules.kindOf(code)]

@Composable
fun XiangqiScreen(level: Int, onBack: () -> Unit) {
    val c = remember { XiangqiController(level) }
    val accent = Palette.Vermilion

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.board.copyOf()
        val mv = withContext(Dispatchers.Default) {
            delay(360)
            c.ai.chooseMove(snapshot, XiangqiRules.BLACK)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.side == XiangqiRules.BLACK) {
            c.applyMove(mv)
        }
    }

    val res = c.result
    GameFrame(
        title = "中国象棋",
        subtitle = "难度 ${levelName(level)} · 你执红先行",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF9F3E7), Color(0xFFF0E4CC), Color(0xFFEADAC0))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when (res.winner) {
                        0 -> "对局结束 · 红方胜"
                        1 -> "对局结束 · 黑方胜"
                        else -> "对局结束 · 和棋"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.side == XiangqiRules.RED -> { dotColor = Color(0xFFB3261E); statusText = "轮到你走棋（红方）" }
                else -> { dotColor = Color(0xFF33302B); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            XiangqiBoardView(
                board = c.board,
                selected = c.selected,
                targets = c.targets,
                lastMove = c.lastMove,
                checkedKing = c.checkedKing,
                enabled = !c.thinking && res == null,
                onTapCell = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("棋谱 · 第 ${c.moveCount} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (c.moveLog.isEmpty()) "红方先行，点击棋子开始对局" else "… " + c.moveLog.takeLast(6).joinToString("  "),
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                color = Palette.Ink,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.14f)))
            Spacer(Modifier.height(8.dp))
            Text("红方被吃", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Text(
                text = if (c.redLost.isEmpty()) "—" else c.redLost.joinToString(" ") { xqGlyph(it) },
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF8E3423),
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("黑方被吃", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Text(
                text = if (c.blackLost.isEmpty()) "—" else c.blackLost.joinToString(" ") { xqGlyph(it) },
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF3A342E),
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("提示：点击棋子查看落点，再点落点即走子；被将军时会亮起红圈。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmallActionButton(
                    text = "悔棋",
                    accent = accent,
                    onClick = { c.undo() },
                    enabled = c.undoCount > 0 && !c.thinking && res == null,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "认输",
                    accent = accent,
                    onClick = { c.resign() },
                    enabled = res == null && !c.thinking,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "重新开始",
                    accent = accent,
                    onClick = { c.reset() },
                    modifier = Modifier.weight(1.2f),
                    filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                val title: String
                val msg: String
                val resAccent: Color
                when (res.winner) {
                    0 -> {
                        title = "红方胜"
                        msg = "恭喜！你以「${res.reason}」击败了 ${levelName(level)} 难度的电脑。"
                        resAccent = Palette.Vermilion
                    }
                    1 -> {
                        title = "黑方胜"
                        msg = if (res.reason == "你选择了认输") "你选择了认输，再来一局找回场子吧。" else "电脑以「${res.reason}」取胜，再试一次吧。"
                        resAccent = Color(0xFF3A342E)
                    }
                    else -> {
                        title = "和棋"
                        msg = "本局和棋：${res.reason}。"
                        resAccent = Palette.InkSoft
                    }
                }
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = title,
                        message = msg,
                        accent = resAccent,
                        onRestart = { c.reset() },
                        onHome = onBack,
                    )
                }
            }
        },
    )
}
