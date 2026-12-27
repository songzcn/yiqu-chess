package com.loomy.yiqu.ui.chess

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.chess.ChessAI
import com.loomy.yiqu.game.chess.ChessNotation
import com.loomy.yiqu.game.chess.ChessPosition
import com.loomy.yiqu.game.chess.ChessRules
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

/** 一局国际象棋的状态与流程控制（玩家执白先行）。 */
class ChessController(val level: Int, val lan: LanSession? = null) {
    /** 本地玩家所执一方：单机执白（0），联机客机执黑（1）。 */
    val mySide: Int = if (lan == null) 0 else lan.mySide
    var pos by mutableStateOf(ChessPosition())
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var pendingPromos by mutableStateOf(IntArray(0))
    var lastMove by mutableStateOf(0)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<ChessResult?>(null)
    var notice by mutableStateOf("")
    var log by mutableStateOf(listOf<String>())
    var whiteCaptured by mutableStateOf(listOf<Int>()) // 白方吃到的黑子
    var blackCaptured by mutableStateOf(listOf<Int>())
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)

    val ai = ChessAI(level)

    data class ChessResult(val winner: Int, val reason: String)

    private class Snap(
        val pos: ChessPosition, val logSize: Int, val whiteCaptured: List<Int>, val blackCaptured: List<Int>,
        val keys: List<Long>, val lastMove: Int, val moveCount: Int,
    )

    private var keys: List<Long> = listOf(pos.positionKey())
    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        pos = ChessPosition()
        selected = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
        lastMove = 0
        thinking = false
        result = null
        notice = ""
        log = emptyList()
        whiteCaptured = emptyList()
        blackCaptured = emptyList()
        moveCount = 0
        keys = listOf(pos.positionKey())
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
    }

    fun tap(sq: Int) {
        if (thinking || result != null || pos.side != mySide || pendingPromos.isNotEmpty()) return
        if (selected >= 0 && targets.contains(sq)) {
            val moves = legalMoves().filter { ChessRules.fromOf(it) == selected && ChessRules.toOf(it) == sq }
            if (moves.isEmpty()) { selected = -1; targets = IntArray(0); return }
            if (moves.size == 1) {
                selected = -1
                targets = IntArray(0)
                doPlayerMove(moves[0])
            } else {
                pendingPromos = moves.toIntArray()
                targets = IntArray(0)
            }
            return
        }
        val code = pos.board[sq]
        if (code != 0 && ChessRules.sideOf(code) == mySide) {
            selected = sq
            targets = legalMoves().filter { ChessRules.fromOf(it) == sq }.map { ChessRules.toOf(it) }.distinct().toIntArray()
        } else {
            selected = -1
            targets = IntArray(0)
        }
    }

    private fun legalMoves(): IntArray {
        val out = IntArray(256)
        val n = pos.genLegal(out, IntArray(256))
        return out.copyOf(n)
    }

    fun choosePromotion(mv: Int) {
        if (pendingPromos.isEmpty() || !pendingPromos.contains(mv)) return
        pendingPromos = IntArray(0)
        doPlayerMove(mv)
    }

    fun cancelPromotion() {
        pendingPromos = IntArray(0)
        selected = -1
        targets = IntArray(0)
    }

    private fun doPlayerMove(mv: Int) {
        undoStack.addLast(Snap(pos.clone(), log.size, whiteCaptured, blackCaptured, keys, lastMove, moveCount))
        undoCount = undoStack.size
        selected = -1
        targets = IntArray(0)
        applyMove(mv)
        if (result == null) {
            if (lan != null) lan.sendMove(mv) else aiRequest++
        }
    }

    fun applyMove(mv: Int) {
        val mover = pos.side
        val next = pos.clone()
        val san = ChessNotation.toSan(next, mv)
        val to = ChessRules.toOf(mv)
        var captured = next.board[to]
        if (ChessRules.isEnPassant(mv)) captured = ChessRules.makePiece(1 - mover, ChessRules.PAWN)
        next.makeMove(mv)
        pos = next
        lastMove = mv
        log = log + san
        if (captured != 0) {
            Juice.capture()
            if (mover == ChessRules.WHITE) whiteCaptured = whiteCaptured + captured else blackCaptured = blackCaptured + captured
        } else Juice.place()
        moveCount++
        keys = keys + next.positionKey()
        val opp = next.side
        val hasMove = next.hasLegalMove()
        val check = next.inCheck()
        if (!hasMove) {
            result = if (check) ChessResult(mover, "将死") else ChessResult(2, "逼和")
            Juice.result(if (result!!.winner == 2) 2 else mover, mySide)
            notice = ""
            return
        }
        if (next.halfmove >= 100) {
            result = ChessResult(2, "50 回合规则")
            Juice.result(2, mySide)
            notice = ""
            return
        }
        val lastKey = keys.last()
        if (keys.count { it == lastKey } >= 3) {
            result = ChessResult(2, "三次重复局面")
            Juice.result(2, mySide)
            notice = ""
            return
        }
        if (check) Juice.alert()
        notice = if (check) "将军！" else ""
    }

    /** 联机：接到对方着法。 */
    fun applyRemote(mv: Int) {
        if (result != null || pos.side == mySide) return
        selected = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
        applyMove(mv)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = ChessResult(mySide, reason)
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
        whiteCaptured = s.whiteCaptured
        blackCaptured = s.blackCaptured
        keys = s.keys
        lastMove = s.lastMove
        moveCount = s.moveCount
        result = null
        notice = ""
        selected = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
    }

    fun resign() {
        if (result == null) {
            lan?.sendResign()
            result = ChessResult(1 - mySide, "你选择了认输")
            Juice.result(1 - mySide, mySide)
        }
        selected = -1
        targets = IntArray(0)
        pendingPromos = IntArray(0)
    }
}

private val CHESS_GLYPHS = arrayOf("\u265A", "\u265B", "\u265C", "\u265D", "\u265E", "\u265F")

fun chessGlyph(code: Int): String = CHESS_GLYPHS[ChessRules.kindOf(code)]

@Composable
fun ChessScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember { ChessController(level, lan) }
    val accent = Palette.Slate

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
        c.thinking = true
        val snapshot = c.pos.clone()
        val mv = withContext(Dispatchers.Default) {
            delay(360)
            c.ai.chooseMove(snapshot)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.pos.side == ChessRules.BLACK) {
            c.applyMove(mv)
        }
    }

    val res = c.result
    val lastFrom = if (c.lastMove != 0) ChessRules.fromOf(c.lastMove) else -1
    val lastTo = if (c.lastMove != 0) ChessRules.toOf(c.lastMove) else -1
    val checkedKing = if (c.result == null && c.pos.inCheck()) ChessRules.findKing(c.pos.board, c.pos.side) else -1

    GameFrame(
        title = "国际象棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "白" else "黑"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执白先行",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF2F6FF), Color(0xFFE6EEFC), Color(0xFFDCE6F7))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when (res.winner) {
                        ChessRules.WHITE -> "对局结束 · 白方胜"
                        ChessRules.BLACK -> "对局结束 · 黑方胜"
                        else -> "对局结束 · 和棋"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.pos.side == c.mySide -> { dotColor = Color(0xFFF2ECDD); statusText = "轮到你走棋（${if (c.mySide == 0) "白方" else "黑方"}）" }
                lan != null -> { dotColor = Color(0xFF2B2520); statusText = "等待对手落子…" }
                else -> { dotColor = Color(0xFF2B2520); statusText = "电脑走棋中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            ChessBoardView(
                board = c.pos.board,
                selected = c.selected,
                targets = c.targets,
                lastFrom = lastFrom,
                lastTo = lastTo,
                checkedKing = checkedKing,
                enabled = !c.thinking && res == null && c.pos.side == c.mySide && c.pendingPromos.isEmpty(),
                onTap = { c.tap(it) },
                modifier = m,
                flip = lan != null && c.mySide == 1,
            )
        },
        info = {
            Text("棋谱 · 第 ${c.moveCount} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (c.log.isEmpty()) "白方先行：点击棋子，再点落点走棋" else c.log.takeLast(12).joinToString(" "),
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                color = Palette.Ink,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.14f)))
            Spacer(Modifier.height(8.dp))
            Text("白方吃子", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Text(
                if (c.whiteCaptured.isEmpty()) "—" else c.whiteCaptured.joinToString(" ") { chessGlyph(it) },
                fontSize = 15.sp, color = Palette.Ink, lineHeight = 22.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("黑方吃子", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Text(
                if (c.blackCaptured.isEmpty()) "—" else c.blackCaptured.joinToString(" ") { chessGlyph(it) },
                fontSize = 15.sp, color = Palette.Ink, lineHeight = 22.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text("含王车易位、吃过路兵、兵升变、将死/逼和/50 回合/三次重复局面判定。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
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
                        Text("兵升变为…", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(
                                ChessRules.QUEEN to "后 ♛",
                                ChessRules.ROOK to "车 ♜",
                                ChessRules.BISHOP to "象 ♝",
                                ChessRules.KNIGHT to "马 ♞",
                            ).forEach { (kind, label) ->
                                val mv = c.pendingPromos.firstOrNull { ChessRules.promoOf(it) == kind }
                                SmallActionButton(
                                    text = label, accent = accent, filled = kind == ChessRules.QUEEN,
                                    onClick = { if (mv != null) c.choosePromotion(mv) },
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SmallActionButton(text = "取消", accent = Palette.InkSoft, onClick = { c.cancelPromotion() })
                    }
                }
            }
            if (res != null) {
                val title: String
                val msg: String
                val resAccent: Color
                when (res.winner) {
                    ChessRules.WHITE -> {
                        title = "白方胜"
                        msg = if (res.reason == "逼和") "本局和棋：逼和。" else "恭喜！你以「${res.reason}」击败了 ${levelName(level)} 难度的电脑。"
                        resAccent = accent
                    }
                    ChessRules.BLACK -> {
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
                // 逼和时 winner 记为 2：上面第一个分支不会命中，这里重新组织
                val isDraw = res.winner == 2 || res.reason == "逼和"
                val lanTitle: String
                val lanMsg: String
                if (lan != null) {
                    when {
                        isDraw -> { lanTitle = "和棋"; lanMsg = "联机对战 · ${res.reason}" }
                        res.winner == c.mySide -> { lanTitle = "你赢啦！"; lanMsg = "联机对战 · ${res.reason} · 对手：${lan.peerName}" }
                        else -> { lanTitle = "惜败"; lanMsg = "联机对战 · ${res.reason} · 再来一局翻盘吧！" }
                    }
                } else {
                    lanTitle = if (isDraw) "和棋" else title
                    lanMsg = if (isDraw) "本局和棋：${res.reason}。" else msg
                }
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = lanTitle,
                        message = lanMsg,
                        accent = if (isDraw) Palette.InkSoft else resAccent,
                        onRestart = { c.restart() },
                        onHome = onBack,
                    )
                }
            }
        },
    )
}