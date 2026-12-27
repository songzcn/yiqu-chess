package com.loomy.yiqu.ui.checkers

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import com.loomy.yiqu.game.checkers.CheckerAI
import com.loomy.yiqu.game.checkers.CheckerBoard
import com.loomy.yiqu.game.checkers.CheckerPosition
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

/** 一局跳棋的状态与流程控制（玩家执红位于下方，向对面角前进）。 */
class CheckersController(val level: Int, val lan: LanSession? = null) {
    /** 本地玩家所执一方：单机为红（0），联机客机为蓝（1）。 */
    val mySide: Int = if (lan == null) 0 else lan.mySide
    var pos by mutableStateOf(CheckerPosition())
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var lastFrom by mutableStateOf(-1)
    var lastTo by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<CheckResult?>(null)
    var notice by mutableStateOf("")
    var log by mutableStateOf(listOf<String>())
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)

    val ai = CheckerAI(level)

    data class CheckResult(val winner: Int, val reason: String)

    private class Snap(val pos: CheckerPosition, val logSize: Int, val lastFrom: Int, val lastTo: Int, val moveCount: Int, val keys: List<Long>)

    private var keys: List<Long> = listOf(pos.key())
    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        pos = CheckerPosition()
        selected = -1
        targets = IntArray(0)
        lastFrom = -1
        lastTo = -1
        thinking = false
        result = null
        notice = ""
        log = emptyList()
        moveCount = 0
        keys = listOf(pos.key())
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
    }

    private fun destOf(from: Int): IntArray = CheckerBoard.destinations(pos.cells, from)

    fun tap(idx: Int) {
        if (thinking || result != null || pos.side != mySide) return
        if (selected >= 0 && targets.contains(idx)) {
            val mv = (selected shl 8) or idx
            selected = -1
            targets = IntArray(0)
            undoStack.addLast(Snap(pos.clone(), log.size, lastFrom, lastTo, moveCount, keys))
            undoCount = undoStack.size
            doMove(mv)
            if (result == null) {
                if (lan != null) lan.sendMove(mv) else aiRequest++
            }
            return
        }
        if (pos.cells[idx] == 1 + mySide) {
            Juice.tap()
            selected = idx
            targets = destOf(idx)
            notice = if (targets.isEmpty()) "这枚棋子现在无路可走" else "点击绿色落点走子（可连跳）"
            if (targets.isEmpty()) selected = -1
        } else {
            selected = -1
            targets = IntArray(0)
            notice = ""
        }
    }

    private fun doMove(mv: Int) {
        val mover = pos.side
        val next = pos.clone()
        val from = mv ushr 8
        val to = mv and 255
        val dist = CheckerBoard.cubeDist(from, to)
        if (dist > 1) Juice.capture() else Juice.place()
        val ended = next.applyMove(mv)
        pos = next
        lastFrom = mv ushr 8
        lastTo = mv and 255
        moveCount++
        log = (listOf("${if (mover == 0) "红方" else "蓝方"}走子（${CheckerBoard.goalProgress(next.cells, mover)}/10 到位）") + log).take(8)
        keys = keys + next.key()
        if (ended && next.winner != -1) {
            result = CheckResult(next.winner, next.winReason)
            Juice.result(next.winner, mySide)
            notice = ""
            return
        }
        val lastKey = keys.last()
        if (keys.count { it == lastKey } >= 3) {
            result = CheckResult(2, "同一局面出现三次（双方均无进展）")
            Juice.result(2, mySide)
            notice = ""
            return
        }
        notice = ""
    }

    fun applyAiMove(mv: Int) {
        if (result == null) doMove(mv)
    }

    /** 联机：接到对方着法。 */
    fun applyRemote(mv: Int) {
        if (result != null || pos.side == mySide) return
        selected = -1
        targets = IntArray(0)
        doMove(mv)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = CheckResult(mySide, reason)
            Juice.result(mySide, mySide)
        }
        selected = -1
        targets = IntArray(0)
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        pos = s.pos
        log = log.take(s.logSize)
        lastFrom = s.lastFrom
        lastTo = s.lastTo
        moveCount = s.moveCount
        keys = s.keys
        result = null
        notice = ""
        selected = -1
        targets = IntArray(0)
    }

    fun resign() {
        if (result == null) {
            lan?.sendResign()
            result = CheckResult(1 - mySide, "你选择了认输")
            Juice.result(1 - mySide, mySide)
        }
        selected = -1
        targets = IntArray(0)
    }
}

@Composable
fun CheckersScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember { CheckersController(level, lan) }
    val accent = Color(0xFF8C5A2B)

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
        if (c.pos.side != 1) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.pos.clone()
        val mv = withContext(Dispatchers.Default) {
            delay(380)
            c.ai.chooseMove(snapshot)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.pos.side == 1) {
            c.applyAiMove(mv)
        }
    }

    val res = c.result
    GameFrame(
        title = "跳棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "红方" else "蓝方"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执红（下方 → 上方角）",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFFF4EC), Color(0xFFFFE9DA), Color(0xFFF9DCC8))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when (res.winner) {
                        0 -> "对局结束 · 红方胜"
                        1 -> "对局结束 · 蓝方胜"
                        else -> "对局结束 · 和棋"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.pos.side == c.mySide -> { dotColor = Color(0xFFC0392B); statusText = "轮到你走棋（${if (c.mySide == 0) "红方" else "蓝方"}）" }
                lan != null -> { dotColor = Color(0xFF2F5C8A); statusText = "等待对手落子…" }
                else -> { dotColor = Color(0xFF2F5C8A); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            CheckersBoardView(
                cells = c.pos.cells,
                selected = c.selected,
                targets = c.targets,
                lastFrom = c.lastFrom,
                lastTo = c.lastTo,
                enabled = !c.thinking && res == null && c.pos.side == c.mySide,
                onTap = { c.tap(it) },
                modifier = m,
                flip = lan != null && c.mySide == 1,
            )
        },
        info = {
            Text("进度 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Box(Modifier.width(8.dp).height(8.dp).background(Color(0xFFC0392B), androidx.compose.foundation.shape.CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("红方到位 ${CheckerBoard.goalProgress(c.pos.cells, 0)} / 10", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.width(8.dp).height(8.dp).background(Color(0xFF2F5C8A), androidx.compose.foundation.shape.CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("蓝方到位 ${CheckerBoard.goalProgress(c.pos.cells, 1)} / 10", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (c.log.isEmpty()) "点击自己的棋子选中，再点绿色落点走子；一次可连续跳跃多步。" else c.log.take(4).joinToString("\n"),
                fontSize = 12.5.sp,
                color = Palette.Ink,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("规则：可走一步相邻空位，或跳过相邻棋子（任意方）落到其后的空位，并可连续跳；先把 10 枚棋子全部走进对面角者胜。连续 3 次重复局面判和。", fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp)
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
                    0 -> {
                        title = "红方胜"
                        msg = "恭喜！你以「${res.reason}」击败了 ${levelName(level)} 难度的电脑。"
                        resAccent = Color(0xFFC0392B)
                    }
                    1 -> {
                        title = "蓝方胜"
                        msg = if (res.reason == "你选择了认输") "你选择了认输，再来一局找回场子吧。" else "电脑以「${res.reason}」取胜，再试一次吧。"
                        resAccent = Color(0xFF2F5C8A)
                    }
                    else -> {
                        title = "和棋"
                        msg = "本局和棋：${res.reason}。"
                        resAccent = Palette.InkSoft
                    }
                }
                var overlayTitle = title
                var overlayMsg = msg
                if (lan != null) {
                    when {
                        res.winner == 2 -> { overlayTitle = "和棋"; overlayMsg = "联机对战 · ${res.reason}" }
                        res.winner == c.mySide -> { overlayTitle = "你赢啦！"; overlayMsg = "联机对战 · ${res.reason} · 对手：${lan.peerName}" }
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