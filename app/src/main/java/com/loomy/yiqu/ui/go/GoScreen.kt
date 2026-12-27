package com.loomy.yiqu.ui.go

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
import com.loomy.yiqu.ui.common.YText as Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.go.GoAI
import com.loomy.yiqu.game.go.GoGeometry
import com.loomy.yiqu.game.go.GoPosition
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.EVENT_LEAVE
import com.loomy.yiqu.ui.common.EVENT_RESTART
import com.loomy.yiqu.ui.common.EVENT_RESIGN
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.LanEventEffect
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.levelLabel
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private const val KOMI = 7.5

fun goCoord(idx: Int, size: Int): String {
    if (idx < 0) return "—"
    val r = idx / size
    val c = idx % size
    val letter = ('A' + c + (if (c >= 8) 1 else 0)).toString()
    return letter + (size - r)
}

/** 一局围棋的状态与流程控制。 */
class GoController(val size: Int, val level: Int, val playerBlack: Boolean, val lan: LanSession? = null) {
    val geo = GoGeometry(size)
    val ai = GoAI(geo, level)
    val playerColor = if (playerBlack) 1 else 2
    val mySide: Int = if (lan == null) 0 else lan.mySide

    var pos by mutableStateOf(GoPosition(geo))
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<GoResult?>(null)
    var notice by mutableStateOf("")
    var territory by mutableStateOf<ByteArray?>(null)
    var aiRequest by mutableStateOf(if (playerBlack) 0 else 1)
    var undoCount by mutableStateOf(0)

    data class GoResult(val winner: Int, val reason: String, val black: Double = 0.0, val white: Double = 0.0)

    private val undoStack = ArrayDeque<GoPosition>()

    fun playerTap(idx: Int) {
        if (thinking || result != null || pos.toMove != playerColor) return
        if (idx < 0 || idx >= geo.n) return
        if (pos.cells[idx].toInt() != 0) return
        val next = pos.copy()
        val cap = next.play(idx)
        if (cap < 0) {
            notice = if (idx == pos.ko) "打劫：不能立即回提" else "禁入点：这里不能落子"
            Juice.invalid()
            return
        }
        notice = if (cap > 0) "提掉对方 $cap 子" else ""
        if (cap > 0) Juice.capture() else Juice.place()
        undoStack.addLast(pos)
        undoCount = undoStack.size
        pos = next
        if (next.consecutivePasses >= 2) {
            endGame()
            return
        }
        if (next.toMove != playerColor) {
            if (lan != null) lan.sendMove(idx) else aiRequest++
        }
    }

    fun playerPass() {
        if (thinking || result != null || pos.toMove != playerColor) return
        undoStack.addLast(pos)
        undoCount = undoStack.size
        val next = pos.copy()
        next.pass()
        pos = next
        notice = "你停了一手"
        Juice.pass()
        if (next.consecutivePasses >= 2) {
            endGame()
            return
        }
        if (next.toMove != playerColor) {
            if (lan != null) lan.sendMove(-1) else aiRequest++
        }
    }

    fun playerResign() {
        if (result == null && !thinking) {
            lan?.sendResign()
            result = GoResult(winner = 3 - playerColor, reason = "认输")
            Juice.lose()
        }
    }

    /** 联机：对方落子（mv < 0 为停一手）。 */
    fun applyRemoteMove(mv: Int) {
        if (result != null) return
        applyAiMove(mv)
        notice = if (mv >= 0) "对手落子 ${goCoord(mv, size)}" else "对手停了一手"
    }

    /** 联机：对方认输 / 离开。 */
    fun peerLeft(reason: String) {
        if (result == null) {
            result = GoResult(winner = playerColor, reason = reason)
            Juice.win()
        }
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }

    /** 由 AI 协程回调落子；mv < 0 表示停一手。 */
    fun applyAiMove(mv: Int) {
        if (result != null) return
        val next = pos.copy()
        if (mv >= 0) {
            val cap = next.play(mv)
            if (cap < 0) {
                next.pass()
                notice = "电脑停了一手"
            } else {
                if (cap > 0) Juice.capture() else Juice.place()
                notice = if (cap > 0) "电脑在 ${goCoord(mv, size)} 落子，提掉 $cap 子" else "电脑落子 ${goCoord(mv, size)}"
            }
        } else {
            next.pass()
            Juice.pass()
            notice = "电脑停了一手（Pass）"
        }
        pos = next
        if (next.consecutivePasses >= 2) endGame()
    }

    private fun endGame() {
        val terr = ByteArray(geo.n)
        val sc = pos.score(KOMI, terr)
        territory = terr
        val winner = if (sc.blackWins) 1 else 2
        val diff = kotlin.math.abs(sc.diff)
        val reason = (if (winner == 1) "黑胜 " else "白胜 ") + String.format(Locale.US, "%.1f", diff) + " 子"
        result = GoResult(winner, reason, sc.black, sc.white)
        val myWon = winner == playerColor
        Juice.result(if (myWon) 0 else 1, 0)
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        pos = undoStack.removeLast()
        undoCount = undoStack.size
        result = null
        territory = null
        notice = ""
    }

    fun reset() {
        undoStack.clear()
        undoCount = 0
        pos = GoPosition(geo)
        result = null
        territory = null
        notice = ""
        thinking = false
        if (lan == null && playerColor == 2) aiRequest++ // 电脑执黑先行
    }
}

@Composable
fun GoScreen(size: Int, level: Int, playerBlack: Boolean, lan: LanSession? = null, onBack: () -> Unit) {
    // 联机时房主执黑先行，客机执白
    val fixedBlack = if (lan != null) (lan.mySide == 0) else playerBlack
    val c = remember(size, level, fixedBlack, lan) { GoController(size, level, fixedBlack, lan) }
    val accent = Palette.Jade

    BackHandler { onBack() }

    LanEventEffect(lan) { ev ->
        when (ev) {
            EVENT_RESIGN -> c.peerLeft("对方认输")
            EVENT_LEAVE -> c.peerLeft("对方离开了房间")
            EVENT_RESTART -> c.reset()
            else -> if (ev >= -1) c.applyRemoteMove(ev)
        }
    }

    LaunchedEffect(c.aiRequest) {
        if (lan != null || c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        if (c.pos.toMove == c.playerColor) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.pos
        val mv = withContext(Dispatchers.Default) {
            delay(300)
            c.ai.chooseMove(snapshot, snapshot.toMove)
        }
        c.thinking = false
        if (c.result == null) c.applyAiMove(mv)
    }

    val res = c.result
    GameFrame(
        title = "围棋",
        subtitle = if (lan != null) "${size} 路 · 联机 · 你执${if (fixedBlack) "黑" else "白"} · 对手 ${lan.peerName}"
        else "${size} 路 · 难度 ${levelLabel(level)} · 你执${if (fixedBlack) "黑" else "白"}${if (fixedBlack) "先行" else "后行"}",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF0FAF5), Color(0xFFE4F6EE), Color(0xFFD5EEE4))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = accent; statusText = "对局结束" }
                c.thinking -> { dotColor = Color(0xFF23201C); statusText = "电脑思考中…" }
                c.pos.toMove == c.playerColor -> {
                    dotColor = if (c.pos.toMove == 1) Color(0xFF23201C) else Color(0xFFDDD7C8)
                    statusText = "轮到你落子（执${if (c.playerColor == 1) "黑" else "白"}）"
                }
                lan != null -> { dotColor = Color(0xFF23201C); statusText = "等待对手落子…" }
                else -> { dotColor = Color(0xFF23201C); statusText = "电脑落子中…" }
            }
            StatusLine(dotColor, statusText)
        },
        board = { m ->
            GoBoardView(
                cells = c.pos.cells,
                boardSize = size,
                ko = c.pos.ko,
                lastMove = c.pos.lastMove,
                territory = c.territory,
                enabled = !c.thinking && res == null && c.pos.toMove == c.playerColor,
                onTap = { c.playerTap(it) },
                modifier = m,
            )
        },
        info = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("提子", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Text(
                    "黑 ${c.pos.capturesBlack}  ·  白 ${c.pos.capturesWhite}",
                    fontSize = 14.sp,
                    color = Palette.Ink,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text("手数 ${c.pos.moveNumber}", fontSize = 11.5.sp, color = Palette.InkSoft)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最后一手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (c.pos.lastMove >= 0) goCoord(c.pos.lastMove, size) else "—",
                    fontSize = 14.sp,
                    color = Palette.Ink,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = c.notice.ifEmpty { if (c.pos.moveNumber == 0) "点击交叉点落子" else "" },
                fontSize = 12.5.sp,
                color = if (c.notice.startsWith("禁入") || c.notice.startsWith("打劫")) Color(0xFFC0392B) else Palette.InkSoft,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
            Spacer(Modifier.height(8.dp))
            Text("中国规则数子：活子 + 围住的空点，白贴 7.5 目；双方连续停一手即终局。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
            Spacer(Modifier.height(4.dp))
            Text("有争议的死子请先提净再停一手；带红圈处为当前劫点，不能立即回提。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋",
                        accent = accent,
                        onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null,
                        modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "停一手",
                    accent = accent,
                    onClick = { c.playerPass() },
                    enabled = !c.thinking && res == null && c.pos.toMove == c.playerColor,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "认输",
                    accent = accent,
                    onClick = { c.playerResign() },
                    enabled = !c.thinking && res == null,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "重开",
                    accent = accent,
                    onClick = { c.restart() },
                    enabled = !c.thinking,
                    modifier = Modifier.weight(1f),
                    filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                val title: String
                val msg: String
                val resAccent: Color
                when {
                    res.reason == "认输" -> {
                        title = "你认输了"
                        msg = "本局由电脑获胜，再来一局吧。"
                        resAccent = Palette.InkSoft
                    }
                    res.reason == "对方认输" || res.reason == "对方离开了房间" -> {
                        title = "你赢了！"
                        msg = "联机对战 · ${res.reason} · 对手：${lan?.peerName ?: ""}"
                        resAccent = accent
                    }
                    res.winner == c.playerColor -> {
                        title = "你赢了！"
                        msg = "数子结果：黑 ${fmt1(res.black)} 子，白 ${fmt1(res.white)} 子（含贴目 $KOMI）。${res.reason}，恭喜战胜 ${levelName(level)} 难度的电脑。"
                        resAccent = accent
                    }
                    else -> {
                        title = "电脑获胜"
                        msg = "数子结果：黑 ${fmt1(res.black)} 子，白 ${fmt1(res.white)} 子（含贴目 $KOMI）。${res.reason}，再试一次吧。"
                        resAccent = Color(0xFF3B5566)
                    }
                }
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = title,
                        message = msg,
                        accent = resAccent,
                        onRestart = { c.restart() },
                        onHome = onBack,
                    )
                }
            }
        },
    )
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
