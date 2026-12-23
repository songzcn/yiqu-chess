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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.go.GoAI
import com.loomy.yiqu.game.go.GoGeometry
import com.loomy.yiqu.game.go.GoPosition
import com.loomy.yiqu.ui.common.GameTopBar
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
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
class GoController(val size: Int, val level: Int, val playerBlack: Boolean) {
    val geo = GoGeometry(size)
    val ai = GoAI(geo, level)
    val playerColor = if (playerBlack) 1 else 2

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
            return
        }
        notice = if (cap > 0) "提掉对方 $cap 子" else ""
        undoStack.addLast(pos)
        undoCount = undoStack.size
        pos = next
        if (next.consecutivePasses >= 2) {
            endGame()
            return
        }
        if (next.toMove != playerColor) aiRequest++
    }

    fun playerPass() {
        if (thinking || result != null || pos.toMove != playerColor) return
        undoStack.addLast(pos)
        undoCount = undoStack.size
        val next = pos.copy()
        next.pass()
        pos = next
        notice = "你停了一手"
        if (next.consecutivePasses >= 2) {
            endGame()
            return
        }
        if (next.toMove != playerColor) aiRequest++
    }

    fun playerResign() {
        if (result == null && !thinking) {
            result = GoResult(winner = 3 - playerColor, reason = "认输")
        }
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
                notice = if (cap > 0) "电脑在 ${goCoord(mv, size)} 落子，提掉 $cap 子" else "电脑落子 ${goCoord(mv, size)}"
            }
        } else {
            next.pass()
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
    }

    fun undo() {
        if (thinking || undoStack.isEmpty()) return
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
        if (playerColor == 2) aiRequest++ // 电脑执黑先行
    }
}

@Composable
fun GoScreen(size: Int, level: Int, playerBlack: Boolean, onBack: () -> Unit) {
    val c = remember(size, level, playerBlack) { GoController(size, level, playerBlack) }
    val accent = Palette.Jade

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0 || c.result != null) return@LaunchedEffect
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF3F1E6), Color(0xFFE8E9DA), Color(0xFFDDE2CE))))
            .systemBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GameTopBar(
                title = "围棋",
                subtitle = "${size} 路 · 难度 ${levelName(level)} · 你执${if (playerBlack) "黑" else "白"}${if (playerBlack) "先行" else "后行"}",
                accent = accent,
                onBack = onBack,
            )

            // 状态条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val dotColor: Color
                val statusText: String
                when {
                    c.result != null -> { dotColor = accent; statusText = "对局结束" }
                    c.thinking -> { dotColor = Color(0xFF23201C); statusText = "电脑思考中…" }
                    c.pos.toMove == c.playerColor -> {
                        dotColor = if (c.pos.toMove == 1) Color(0xFF23201C) else Color(0xFFDDD7C8)
                        statusText = "轮到你落子（执${if (c.playerColor == 1) "黑" else "白"}）"
                    }
                    else -> { dotColor = Color(0xFF23201C); statusText = "电脑落子中…" }
                }
                Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
                Spacer(Modifier.width(8.dp))
                Text(statusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
            }

            // 棋盘
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                GoBoardView(
                    cells = c.pos.cells,
                    boardSize = size,
                    ko = c.pos.ko,
                    lastMove = c.pos.lastMove,
                    territory = c.territory,
                    enabled = !c.thinking && c.result == null && c.pos.toMove == c.playerColor,
                    onTap = { c.playerTap(it) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 信息条
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Palette.Card.copy(alpha = 0.82f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("提子", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "黑 ${c.pos.capturesBlack}  ·  白 ${c.pos.capturesWhite}",
                        fontSize = 13.sp,
                        color = Palette.Ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text("手数 ${c.pos.moveNumber}  ·  贴目 $KOMI", fontSize = 11.5.sp, color = Palette.InkSoft)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("最后一手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (c.pos.lastMove >= 0) goCoord(c.pos.lastMove, size) else "—",
                        fontSize = 13.sp,
                        color = Palette.Ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = c.notice.ifEmpty { if (c.pos.moveNumber == 0) "点击交叉点落子" else "" },
                        fontSize = 12.sp,
                        color = if (c.notice.startsWith("禁入") || c.notice.startsWith("打劫")) Color(0xFFC0392B) else Palette.InkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            // 操作栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmallActionButton(
                    text = "悔棋",
                    accent = accent,
                    onClick = { c.undo() },
                    enabled = c.undoCount > 0 && !c.thinking && c.result == null,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "停一手",
                    accent = accent,
                    onClick = { c.playerPass() },
                    enabled = !c.thinking && c.result == null && c.pos.toMove == c.playerColor,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "认输",
                    accent = accent,
                    onClick = { c.playerResign() },
                    enabled = !c.thinking && c.result == null,
                    modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "重开",
                    accent = accent,
                    onClick = { c.reset() },
                    enabled = !c.thinking,
                    modifier = Modifier.weight(1f),
                    filled = true,
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        val res = c.result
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.padding(horizontal = 30.dp)) {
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
        }
    }
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)