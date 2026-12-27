package com.loomy.yiqu.ui.tictactoe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.tictactoe.TttAI
import com.loomy.yiqu.game.tictactoe.TttRules
import com.loomy.yiqu.audio.Juice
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
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 一局井字棋的状态与流程控制（玩家执 X 先行）。 */
class TttController(val level: Int, val lan: LanSession? = null) {
    /** 本地玩家所执符号：1 = X（单机房主），2 = O（联机客机）。 */
    val mySymbol: Int = if (lan == null) 1 else if (lan.mySide == 0) 1 else 2
    val myTurn: Boolean get() = playerTurn == (mySymbol == 1)
    var board by mutableStateOf(IntArray(9))
    var lastMove by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<TttResult?>(null)
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var playerTurn by mutableStateOf(true)

    val ai = TttAI(level)

    /** winner：1 = 玩家（X），2 = 电脑（O），3 = 平局 */
    data class TttResult(val winner: Int, val reason: String)

    private class Snap(val board: IntArray, val lastMove: Int, val moveCount: Int, val playerTurn: Boolean)

    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        board = IntArray(9)
        lastMove = -1
        thinking = false
        result = null
        notice = ""
        moveCount = 0
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
        playerTurn = true
    }

    fun tap(idx: Int) {
        if (thinking || result != null || !myTurn) return
        if (idx !in 0..8 || board[idx] != 0) return
        undoStack.addLast(Snap(board.copyOf(), lastMove, moveCount, playerTurn))
        undoCount = undoStack.size
        place(idx, mySymbol)
        if (result == null) {
            if (lan != null) lan.sendMove(idx) else aiRequest++
        }
    }

    private fun place(idx: Int, player: Int) {
        if (player == 1) {
            if (moveCount == 0) Juice.tap() else Juice.place()
        } else Juice.place()
        val nb = board.copyOf()
        nb[idx] = player
        board = nb
        lastMove = idx
        moveCount++
        playerTurn = player != 1
        when (val st = TttRules.status(nb)) {
            0 -> {}
            1 -> { result = TttResult(1, "三子连线"); notice = ""; Juice.result(if (mySymbol == 1) 0 else 1, 0) }
            2 -> { result = TttResult(2, "三子连线"); notice = ""; Juice.result(if (mySymbol == 2) 0 else 1, 0) }
            else -> { result = TttResult(3, "九格已满"); notice = ""; Juice.pass() }
        }
    }

    fun applyAiMove(idx: Int) {
        if (result != null || idx < 0 || board[idx] != 0) return
        place(idx, 2)
    }

    /** 联机：接到对方落子。 */
    fun applyRemote(idx: Int) {
        if (result != null || myTurn || idx !in 0..8 || board[idx] != 0) return
        place(idx, 3 - mySymbol)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = TttResult(mySymbol, reason)
            Juice.win()
        }
        notice = ""
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        board = s.board
        lastMove = s.lastMove
        moveCount = s.moveCount
        playerTurn = s.playerTurn
        result = null
        notice = ""
    }

    fun resign() {
        if (result == null) {
            lan?.sendResign()
            result = TttResult(3 - mySymbol, "你选择了认输")
            Juice.lose()
        }
        notice = ""
    }
}

@Composable
fun TttScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember { TttController(level, lan) }
    val accent = Color(0xFF6B4A8A)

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
        if (c.playerTurn) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.board.copyOf()
        val mv = withContext(Dispatchers.Default) {
            delay(300)
            c.ai.chooseMove(snapshot, 2)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && !c.playerTurn) c.applyAiMove(mv)
    }

    val res = c.result
    val winLine = TttRules.winLine(c.board)
    GameFrame(
        title = "井字棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySymbol == 1) " X" else " O"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执 X 先行",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFAF6FF), Color(0xFFF0E8FF), Color(0xFFE6DCFF))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when (res.winner) {
                        1 -> "对局结束 · 你（X）获胜"
                        2 -> "对局结束 · 电脑（O）获胜"
                        else -> "对局结束 · 平局"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.myTurn -> { dotColor = Color(0xFFB3392E); statusText = "轮到你落子（${if (c.mySymbol == 1) "X" else "O"}）" }
                lan != null -> { dotColor = Color(0xFF2F5C8A); statusText = "等待对手落子…" }
                else -> { dotColor = Color(0xFF2F5C8A); statusText = "电脑落子中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            TttBoardView(
                board = c.board,
                lastMove = c.lastMove,
                winLine = if (res != null) winLine else null,
                enabled = !c.thinking && res == null && c.myTurn,
                onTap = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "双方轮流在 3×3 格中落子，横、竖、斜任意方向先连成三子者胜；九格填满仍无三子连线即为平局。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            val desc = when (level) {
                1 -> "入门：电脑经常走错，随便下也能赢。"
                2 -> "初级：一半时间认真、一半时间放水。"
                3 -> "中级：偶尔失误，需要抓住机会。"
                4 -> "高级：几乎不犯错，想赢要下出「双威胁」。"
                else -> "大师：完美计算、永不失误——最好也只能逼平它。"
            }
            Text(desc, fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp)
            Spacer(Modifier.height(6.dp))
            Text("提示：先手占角、后手占中；同时制造两个「下一步就成三」的威胁才能取胜。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = accent, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = accent, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = accent, onClick = { c.restart() },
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
                    1 -> { title = "你赢了！"; msg = "三子连线，漂亮！"; resAccent = accent }
                    2 -> {
                        title = "电脑获胜"
                        msg = if (res.reason == "你选择了认输") "你选择了认输，再来一局吧。" else "电脑先连成三子，再试一次吧。"
                        resAccent = Color(0xFF3B5566)
                    }
                    else -> { title = "平局"; msg = "九格已满，双方都未能连成三子。"; resAccent = Palette.InkSoft }
                }
                var overlayTitle = title
                var overlayMsg = msg
                if (lan != null) {
                    when {
                        res.winner == c.mySymbol -> { overlayTitle = "你赢啦！"; overlayMsg = "联机对战 · ${res.reason} · 对手：${lan.peerName}" }
                        res.winner == 3 -> { overlayTitle = "平局"; overlayMsg = "联机对战 · ${res.reason}" }
                        else -> { overlayTitle = "惜败"; overlayMsg = "联机对战 · ${res.reason} · 再来一局翻盘吧！" }
                    }
                }
                OverlayScrim {
                    ResultOverlay(visible = true, title = overlayTitle, message = overlayMsg, accent = resAccent, onRestart = { c.restart() }, onHome = onBack)
                }
            }
        },
    )
}