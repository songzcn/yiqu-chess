package com.loomy.yiqu.ui.dsq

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.dsq.DsqAI
import com.loomy.yiqu.game.dsq.DsqPosition
import com.loomy.yiqu.game.dsq.DsqRules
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

/** 一局斗兽棋的状态与流程控制（玩家执红方，位于下方先行）。 */
class DsqController(val level: Int) {
    var pos by mutableStateOf(DsqPosition())
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var lastFrom by mutableStateOf(-1)
    var lastTo by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<DsqResult?>(null)
    var notice by mutableStateOf("")
    var log by mutableStateOf(listOf<String>())
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)

    val ai = DsqAI(level)

    data class DsqResult(val winner: Int, val reason: String)

    private class Snap(val pos: DsqPosition, val logSize: Int, val lastFrom: Int, val lastTo: Int, val moveCount: Int, val keys: List<Long>)

    private var keys: List<Long> = listOf(pos.key())
    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        pos = DsqPosition()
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

    private fun legalMoves(): IntArray {
        val out = IntArray(64)
        val n = DsqRules.genMoves(pos.board, pos.side, out)
        return out.copyOf(n)
    }

    fun tap(idx: Int) {
        if (thinking || result != null || pos.side != 0) return
        if (selected >= 0 && targets.contains(idx)) {
            val mv = (selected shl 6) or idx
            selected = -1
            targets = IntArray(0)
            if (legalMoves().contains(mv)) {
                undoStack.addLast(Snap(pos.clone(), log.size, lastFrom, lastTo, moveCount, keys))
                undoCount = undoStack.size
                doMove(mv)
                if (result == null) aiRequest++
            }
            return
        }
        val code = pos.board[idx]
        if (code != 0 && DsqRules.sideOf(code) == 0) {
            selected = idx
            val t = legalMoves().filter { (it ushr 6) == idx }.map { it and 63 }.toIntArray()
            targets = t
            notice = if (t.isEmpty()) "这枚棋子现在不能移动" else ""
            if (t.isEmpty()) selected = -1
        } else {
            selected = -1
            targets = IntArray(0)
            notice = ""
        }
    }

    private fun doMove(mv: Int) {
        val mover = pos.side
        val next = pos.clone()
        val from = mv ushr 6
        val to = mv and 63
        val attacker = next.board[from]
        val defender = next.board[to]
        val desc = when {
            defender != 0 -> "${sideName(mover)}${DsqRules.NAMES[DsqRules.rankOf(attacker)]} 吃掉 ${sideName(1 - mover)}${DsqRules.NAMES[DsqRules.rankOf(defender)]}"
            DsqRules.WATER[to] && !DsqRules.WATER[from] -> "${sideName(mover)}${DsqRules.NAMES[DsqRules.rankOf(attacker)]} 跳入河流"
            DsqRules.WATER[to] -> "${sideName(mover)}${DsqRules.NAMES[DsqRules.rankOf(attacker)]} 游入河流"
            else -> null
        }
        next.applyMove(mv)
        pos = next
        lastFrom = from
        lastTo = to
        moveCount++
        if (desc != null) log = (listOf(desc) + log).take(8)
        keys = keys + next.key()
        if (next.winner == 0 || next.winner == 1) {
            result = DsqResult(next.winner, next.winReason)
            notice = ""
            return
        }
        val lastKey = keys.last()
        if (keys.count { it == lastKey } >= 3) {
            result = DsqResult(2, "同一局面出现三次")
        }
    }

    private fun sideName(side: Int): String = if (side == 0) "我方" else "电脑"

    fun applyAiMove(mv: Int) {
        if (result != null) return
        doMove(mv)
    }

    fun undo() {
        if (thinking || undoStack.isEmpty()) return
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
        if (result == null) result = DsqResult(1, "你选择了认输")
        selected = -1
        targets = IntArray(0)
    }
}

@Composable
fun DsqScreen(level: Int, onBack: () -> Unit) {
    val c = remember { DsqController(level) }
    val accent = Color(0xFF8C5A2B)

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        if (c.pos.side != 1) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.pos.clone()
        val mv = withContext(Dispatchers.Default) {
            delay(360)
            c.ai.chooseMove(snapshot)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.pos.side == 1) {
            c.applyAiMove(mv)
        }
    }

    val res = c.result
    GameFrame(
        title = "斗兽棋",
        subtitle = "难度 ${levelName(level)} · 你执红方先行",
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
                        0 -> "对局结束 · 红方胜"
                        1 -> "对局结束 · 蓝方胜"
                        else -> "对局结束 · 和棋"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.pos.side == 0 -> { dotColor = Color(0xFFB3392E); statusText = "轮到你走棋（红方）" }
                else -> { dotColor = Color(0xFF2F5C8A); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            DsqBoardView(
                board = c.pos.board,
                selected = c.selected,
                targets = c.targets,
                lastFrom = c.lastFrom,
                lastTo = c.lastTo,
                enabled = !c.thinking && res == null && c.pos.side == 0,
                onTap = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("战报 · 第 ${c.moveCount} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            if (c.log.isEmpty()) {
                Text("点击己方棋子选中，再点落点走棋。", fontSize = 13.sp, color = Palette.InkSoft)
            } else {
                c.log.take(4).forEachIndexed { i, line ->
                    Text(line, fontSize = if (i == 0) 13.5.sp else 12.5.sp, fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal, color = if (i == 0) Palette.Ink else Palette.InkSoft, lineHeight = 19.sp)
                    Spacer(Modifier.height(2.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
            Spacer(Modifier.height(5.dp))
            Text("象>狮>虎>豹>狼>狗>猫>鼠；鼠可吃象，象不能吃鼠。", fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp)
            Text("鼠可下水；狮、虎可跳河（河中有鼠则被挡）；对方陷阱里的棋子可被任意棋子吃；进入对方兽穴即胜。", fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text("我方：红圈 · 电脑：蓝圈；「陷」为陷阱，「穴」为兽穴。", fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp)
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
                    0 -> {
                        title = "红方胜"
                        msg = "恭喜！你以「${res.reason}」击败了 ${levelName(level)} 难度的电脑。"
                        resAccent = Color(0xFFB3392E)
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
                OverlayScrim {
                    ResultOverlay(visible = true, title = title, message = msg, accent = resAccent, onRestart = { c.reset() }, onHome = onBack)
                }
            }
        },
    )
}