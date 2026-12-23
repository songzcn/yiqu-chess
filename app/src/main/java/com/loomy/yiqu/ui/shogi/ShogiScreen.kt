package com.loomy.yiqu.ui.shogi

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.shogi.ShogiAI
import com.loomy.yiqu.game.shogi.ShogiNotation
import com.loomy.yiqu.game.shogi.ShogiPosition
import com.loomy.yiqu.game.shogi.ShogiRules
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

/** 一局日本将棋的状态与流程控制（玩家执先手，位于下方）。 */
class ShogiController(val level: Int) {
    var pos by mutableStateOf(ShogiPosition())
    var selected by mutableStateOf(-1)
    var handSel by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var pendingPromos by mutableStateOf(IntArray(0))
    var lastMove by mutableStateOf(0)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<ShogiResult?>(null)
    var notice by mutableStateOf("")
    var log by mutableStateOf(listOf<String>())
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)

    val ai = ShogiAI(level)

    data class ShogiResult(val winner: Int, val reason: String)

    private class Snap(val pos: ShogiPosition, val logSize: Int, val keys: List<Long>, val lastMove: Int, val moveCount: Int)

    private var keys: List<Long> = listOf(pos.positionKey())
    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        pos = ShogiPosition()
        selected = -1
        handSel = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
        lastMove = 0
        thinking = false
        result = null
        notice = ""
        log = emptyList()
        moveCount = 0
        keys = listOf(pos.positionKey())
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
    }

    private fun legalMoves(): IntArray {
        val out = IntArray(600)
        val n = pos.genLegal(out, IntArray(600))
        return out.copyOf(n)
    }

    fun tapBoard(sq: Int) {
        if (thinking || result != null || pos.side != 0 || pendingPromos.isNotEmpty()) return
        if (handSel >= 0) {
            val moves = legalMoves().filter { ShogiRules.fromOf(it) == 81 + handSel && ShogiRules.toOf(it) == sq }
            if (moves.isNotEmpty()) {
                doPlayerMove(moves[0])
            } else {
                handSel = -1
                targets = IntArray(0)
                notice = ""
            }
            return
        }
        if (selected >= 0 && targets.contains(sq)) {
            val moves = legalMoves().filter { ShogiRules.fromOf(it) == selected && ShogiRules.toOf(it) == sq }
            if (moves.isEmpty()) {
                selected = -1
                targets = IntArray(0)
                return
            }
            if (moves.size == 1) {
                doPlayerMove(moves[0])
            } else {
                pendingPromos = moves.toIntArray()
                targets = IntArray(0)
            }
            return
        }
        val code = pos.board[sq]
        if (code != 0 && ShogiRules.sideOf(code) == 0) {
            selected = sq
            handSel = -1
            val t = legalMoves().filter { ShogiRules.fromOf(it) == sq }.map { ShogiRules.toOf(it) }.distinct().toIntArray()
            targets = t
            notice = if (t.isEmpty()) "这枚棋子现在不能移动" else ""
            if (t.isEmpty()) selected = -1
        } else {
            selected = -1
            targets = IntArray(0)
            notice = ""
        }
    }

    fun tapHand(h: Int) {
        if (thinking || result != null || pos.side != 0 || pendingPromos.isNotEmpty()) return
        if (pos.hand[0][h] <= 0) return
        if (handSel == h) {
            handSel = -1
            targets = IntArray(0)
            notice = ""
            return
        }
        val t = legalMoves().filter { ShogiRules.fromOf(it) == 81 + h }.map { ShogiRules.toOf(it) }.distinct().toIntArray()
        if (t.isEmpty()) {
            handSel = -1
            targets = IntArray(0)
            notice = "这枚持驹暂时无处可下（或已违禁）"
            return
        }
        selected = -1
        handSel = h
        targets = t
        notice = "选择空点打入「${ShogiRules.KANJI[ShogiNotation.handIndexToType(h)]}」"
    }

    fun choosePromotion(promote: Boolean) {
        val mv = pendingPromos.firstOrNull { ShogiRules.isPromote(it) == promote } ?: return
        pendingPromos = IntArray(0)
        doPlayerMove(mv)
    }

    fun cancelPromotion() {
        pendingPromos = IntArray(0)
        selected = -1
        targets = IntArray(0)
    }

    private fun doPlayerMove(mv: Int) {
        undoStack.addLast(Snap(pos.clone(), log.size, keys, lastMove, moveCount))
        undoCount = undoStack.size
        selected = -1
        handSel = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
        applyMove(mv)
        if (result == null) aiRequest++
    }

    fun applyMove(mv: Int) {
        val mover = pos.side
        val next = pos.clone()
        val notation = ShogiNotation.toNotation(next.board, mv)
        next.makeMove(mv)
        pos = next
        lastMove = mv
        log = log + ((if (mover == 0) "▲" else "△") + notation)
        moveCount++
        keys = keys + next.positionKey()
        val opp = next.side
        if (!next.hasLegalMove()) {
            result = ShogiResult(mover, if (next.inCheck()) "将死" else "无子可动")
            notice = ""
            return
        }
        notice = if (next.inCheck()) "王手！" else ""
        val lastKey = keys.last()
        if (keys.count { it == lastKey } >= 3) {
            result = ShogiResult(2, "同一局面出现三次")
        }
    }

    fun undo() {
        if (thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        pos = s.pos
        log = log.take(s.logSize)
        keys = s.keys
        lastMove = s.lastMove
        moveCount = s.moveCount
        result = null
        notice = ""
        selected = -1
        handSel = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
    }

    fun resign() {
        if (result == null) result = ShogiResult(1, "你选择了认输")
        selected = -1
        handSel = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
    }
}

@Composable
private fun HandChip(text: String, accent: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent else Palette.Card)
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else Palette.Ink,
            fontFamily = FontFamily.Serif,
        )
    }
}

@Composable
fun ShogiScreen(level: Int, onBack: () -> Unit) {
    val c = remember { ShogiController(level) }
    val accent = Palette.VermilionDark

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.pos.clone()
        val mv = withContext(Dispatchers.Default) {
            delay(360)
            c.ai.chooseMove(snapshot)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.pos.side == 1) {
            c.applyMove(mv)
        }
    }

    val res = c.result
    val lastFrom = if (c.lastMove != 0) ShogiRules.fromOf(c.lastMove).let { if (it >= 81) -1 else it } else -1
    val lastTo = if (c.lastMove != 0) ShogiRules.toOf(c.lastMove) else -1
    val checkedKing = if (res == null && c.pos.inCheck()) ShogiRules.findKing(c.pos.board, c.pos.side) else -1

    GameFrame(
        title = "日本将棋",
        subtitle = "难度 ${levelName(level)} · 你执先手（▲）",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF6EFDF), Color(0xFFEFE2C6), Color(0xFFE6D5B2))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when (res.winner) {
                        0 -> "对局结束 · 先手胜"
                        1 -> "对局结束 · 后手胜"
                        else -> "对局结束 · 和棋"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.pos.side == 0 -> { dotColor = Color(0xFF8E3423); statusText = "轮到你走棋（先手）" }
                else -> { dotColor = Color(0xFF33302B); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            ShogiBoardView(
                board = c.pos.board,
                selected = c.selected,
                targets = c.targets,
                lastFrom = lastFrom,
                lastTo = lastTo,
                checkedKing = checkedKing,
                enabled = !c.thinking && res == null && c.pos.side == 0 && c.pendingPromos.isEmpty(),
                onTap = { c.tapBoard(it) },
                modifier = m,
            )
        },
        info = {
            Text("棋谱 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (c.log.isEmpty()) "先手先行：点击棋子再点落点；点击下方持驹可打入" else c.log.takeLast(8).joinToString("  "),
                fontSize = 13.5.sp,
                fontFamily = FontFamily.Serif,
                color = Palette.Ink,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.14f)))
            Spacer(Modifier.height(6.dp))
            Text("你的持驹（点击选中后，在棋盘空点打入）", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            if ((0 until ShogiRules.HAND_TYPES).none { c.pos.hand[0][it] > 0 }) {
                Text("—", fontSize = 13.sp, color = Palette.InkSoft)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (h in 0 until ShogiRules.HAND_TYPES) {
                        if (c.pos.hand[0][h] > 0) {
                            HandChip(
                                text = "${ShogiRules.KANJI[ShogiNotation.handIndexToType(h)]}×${c.pos.hand[0][h]}",
                                accent = accent,
                                selected = c.handSel == h,
                                onClick = { c.tapHand(h) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            val oppHand = (0 until ShogiRules.HAND_TYPES).filter { c.pos.hand[1][it] > 0 }
                .joinToString("  ") { "${ShogiRules.KANJI[ShogiNotation.handIndexToType(it)]}×${c.pos.hand[1][it]}" }
            Text("电脑持驹：${if (oppHand.isEmpty()) "—" else oppHand}", fontSize = 11.5.sp, color = Palette.InkSoft)
            Spacer(Modifier.height(6.dp))
            Text("规则：吃掉的棋子进入持驹可打入；进入对方阵地（前三排）可升变；歩/香/桂有最低升变与打入限制；王手需应将。", fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp)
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
            if (c.pendingPromos.isNotEmpty()) {
                OverlayScrim {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Palette.Card)
                            .border(1.5.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("要升变为「${ShogiRules.KANJI[ShogiRules.PROMOTE[ShogiRules.typeOf(c.pos.board[ShogiRules.fromOf(c.pendingPromos[0])])]]}」吗？", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SmallActionButton(text = "成る（升变）", accent = accent, filled = true, onClick = { c.choosePromotion(true) })
                            SmallActionButton(text = "不成", accent = Palette.InkSoft, onClick = { c.choosePromotion(false) })
                            SmallActionButton(text = "取消", accent = Palette.InkFaint, onClick = { c.cancelPromotion() })
                        }
                    }
                }
            }
            if (res != null) {
                val title: String
                val msg: String
                val resAccent: Color
                when (res.winner) {
                    0 -> {
                        title = "先手胜"
                        msg = "恭喜！你以「${res.reason}」击败了 ${levelName(level)} 难度的电脑。"
                        resAccent = accent
                    }
                    1 -> {
                        title = "后手胜"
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
                        visible = true, title = title, message = msg, accent = resAccent,
                        onRestart = { c.reset() }, onHome = onBack,
                    )
                }
            }
        },
    )
}