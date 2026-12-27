package com.loomy.yiqu.ui.kalah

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.kalah.KalahAI
import com.loomy.yiqu.game.kalah.KalahGame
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
import kotlin.random.Random

private val KALAH_ACCENT = Color(0xFFB0642F)

class KalahController(val level: Int, val lan: LanSession? = null) {
    val game = KalahGame()
    val ai = KalahAI(level)
    /** 单机 = 0（下方）；联机房主 = 0（下方）、客机 = 1（上方）。 */
    val mySide: Int = if (lan == null) 0 else lan.mySide
    val myPits: IntRange get() = game.pitsOf(mySide)
    var board by mutableStateOf(game.initial())
    var turn by mutableStateOf(0)          // 0 = 下方一方，1 = 上方一方
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<Int?>(null)  // null 进行中；0 玩家胜；1 电脑胜；2 平
    var notice by mutableStateOf("")
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var lastPit by mutableStateOf(-1)

    private class Snap(val board: IntArray, val turn: Int, val moveCount: Int)
    private val undoStack = ArrayDeque<Snap>()

    fun reset() {
        board = game.initial(); turn = 0; thinking = false; result = null; notice = ""; moveCount = 0
        undoStack.clear(); undoCount = 0; aiRequest = 0; lastPit = -1
    }

    fun tap(pit: Int) {
        if (thinking || result != null || turn != mySide) return
        if (pit !in myPits) return
        if (board[pit] == 0) {
            notice = "这个坑是空的，换一个吧"
            Juice.invalid()
            return
        }
        undoStack.addLast(Snap(board, turn, moveCount))
        undoCount = undoStack.size
        play(pit, mySide)
        if (lan != null && result == null && turn != mySide) lan.sendMove(pit)
    }

    /** 联机：接到对方所选的坑。 */
    fun applyRemote(pit: Int) {
        if (result != null || turn == mySide) return
        if (pit !in game.pitsOf(1 - mySide)) return
        if (board[pit] == 0) return
        play(pit, 1 - mySide)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = mySide
            Juice.win()
        }
        notice = ""
    }

    private fun play(pit: Int, side: Int) {
        val (nb, again) = game.apply(board, side, pit)
        board = nb
        lastPit = pit
        moveCount++
        val who = if (lan != null) (if (side == mySide) "你" else "对手") else (if (side == 0) "你" else "电脑")
        notice = if (again) (if (side == 0 || lan == null) "${if (side == 0) "最后一颗落进自己的仓，可以再走一次！" else "电脑的棋子落进了它的仓，再走一次"}" else "${who}最后一颗落进自己的仓，再走一次") else ""
        Juice.place()
        val r = game.result(nb)
        if (r != -1) {
            board = game.settle(nb)
            result = r
            if (r == mySide) Juice.win() else if (r == 2) Juice.pass() else Juice.lose()
            return
        }
        if (again) {
            turn = side
        } else {
            turn = 1 - side
        }
        if (lan == null && turn == 1) aiRequest++
    }

    fun applyAiMove(pit: Int) {
        if (lan != null || result != null || turn != 1) return
        thinking = false
        play(pit, 1)
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        board = s.board; turn = 0; moveCount = s.moveCount; result = null; notice = ""; lastPit = -1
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

private class KalahGeom(w: Float, h: Float) {
    val pad = minOf(w, h) * 0.04f
    val storeW = (w - pad * 2) * 0.12f
    val pitW = (w - pad * 2 - storeW * 2) / 6f
    val rowH = (h - pad * 2) / 2f

    // 顶行：电脑坑 12..7（左→右），左端为电脑仓 13；底行：玩家坑 0..5（左→右），右端为玩家仓 6
    fun pitRect(i: Int): FloatArray {
        return if (i <= 5) {
            floatArrayOf(pad + storeW + i * pitW, pad + rowH, pitW, rowH)
        } else {
            // 12 在最左，7 在最右
            val col = 12 - i
            floatArrayOf(pad + storeW + (if (i == 13) 0 else col) * pitW + (if (i == 13) 0f else 0f), pad, pitW, rowH)
        }
    }

    fun storeRect(i: Int): FloatArray = if (i == 6) floatArrayOf(pad + storeW + 6 * pitW, pad + rowH, storeW, rowH) else floatArrayOf(pad, pad, storeW, rowH)

    fun hit(x: Float, y: Float): Int {
        // 返回坑编号 0..13，没点中返回 -1
        val bottom = y > pad + rowH
        if (bottom) {
            if (x >= pad + storeW + 6 * pitW) return 6
            val c = ((x - pad - storeW) / pitW).toInt()
            return if (c in 0..5) c else -1
        } else {
            if (x < pad + storeW) return 13
            val c = ((x - pad - storeW) / pitW).toInt()
            return if (c in 0..5) 12 - c else -1
        }
    }
}

@Composable
private fun KalahBoardView(
    board: IntArray,
    enabled: Boolean,
    lastPit: Int,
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
                        val g = KalahGeom(size.width.toFloat(), size.height.toFloat())
                        val hit = g.hit(p.x, p.y)
                        if (hit >= 0) onTap(hit)
                    }
                },
        ) {
            val g = KalahGeom(size.width, size.height)
            drawKalah(g, board, lastPit)
        }
    }
}

private fun DrawScope.drawKalah(g: KalahGeom, board: IntArray, lastPit: Int) {
    val w = size.width
    val h = size.height
    val radius = CornerRadius(minOf(w, h) * 0.05f, minOf(w, h) * 0.05f)
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFE9C48B), Color(0xFFC99A5A), Color(0xFFA9793F))),
        topLeft = Offset(0f, 0f), size = Size(w, h), cornerRadius = radius,
    )
    drawRoundRect(Color(0xFF6E4A24).copy(alpha = 0.6f), Offset(0f, 0f), Size(w, h), radius, style = Stroke(minOf(w, h) * 0.015f))

    fun drawStones(cx: Float, cy: Float, count: Int, rad: Float, big: Float) {
        if (count == 0) return
        // 颗数用「环形排列 + 中间数字」呈现
        drawCircle(Color(0xFF3B2A18).copy(alpha = 0.25f), big, Offset(cx, cy))
        val cols = 4
        val colsN = if (count > 12) 4 else 3
        val rowsN = (count + colsN - 1) / colsN
        val gap = rad * 2.25f
        var k = 0
        for (r in 0 until rowsN) {
            val cnt = minOf(colsN, count - r * colsN)
            for (c in 0 until cnt) {
                val x = cx + (c - (cnt - 1) / 2f) * gap
                val y = cy + (r - (rowsN - 1) / 2f) * gap
                drawCircle(Color(0xFFF3E6C8), rad, Offset(x, y))
                drawCircle(Color(0xFF8A6A2F), rad, Offset(x, y), style = Stroke(rad * 0.22f))
                k++
            }
        }
    }

    val cell = g.pitW * 0.80f
    // 玩家坑
    for (i in 0..5) {
        val r = g.pitRect(i)
        val cx = r[0] + r[2] / 2
        val cy = r[1] + r[3] / 2
        drawOval(Color(0xFF7A4E1F).copy(alpha = 0.85f), Offset(cx - r[2] * 0.44f, cy - r[3] * 0.40f), Size(r[2] * 0.88f, r[3] * 0.80f))
        drawOval(Color(0xFFFFF3D6).copy(alpha = 0.5f), Offset(cx - r[2] * 0.44f, cy - r[3] * 0.40f), Size(r[2] * 0.88f, r[3] * 0.80f), style = Stroke(r[2] * 0.04f))
        drawStones(cx, cy, board[i], cell * 0.105f, cell * 0.36f)
        if (i == lastPit) drawOval(Color(0xFFFFD86B), Offset(cx - r[2] * 0.44f, cy - r[3] * 0.40f), Size(r[2] * 0.88f, r[3] * 0.80f), style = Stroke(r[2] * 0.05f))
        if (board[i] == 0) continue
    }
    // 电脑坑 12..7
    for (i in 7..12) {
        val r = g.pitRect(i)
        val cx = r[0] + r[2] / 2
        val cy = r[1] + r[3] / 2
        drawOval(Color(0xFF5A3A18).copy(alpha = 0.85f), Offset(cx - r[2] * 0.44f, cy - r[3] * 0.40f), Size(r[2] * 0.88f, r[3] * 0.80f))
        drawOval(Color(0xFFFFF3D6).copy(alpha = 0.35f), Offset(cx - r[2] * 0.44f, cy - r[3] * 0.40f), Size(r[2] * 0.88f, r[3] * 0.80f), style = Stroke(r[2] * 0.04f))
        drawStones(cx, cy, board[i], cell * 0.105f, cell * 0.36f)
        if (i == lastPit) drawOval(Color(0xFFFFD86B), Offset(cx - r[2] * 0.44f, cy - r[3] * 0.40f), Size(r[2] * 0.88f, r[3] * 0.80f), style = Stroke(r[2] * 0.05f))
    }
    // 仓
    for (s in intArrayOf(6, 13)) {
        val r = g.storeRect(s)
        val cx = r[0] + r[2] / 2 + if (s == 6) r[2] * 0.0f else 0f
        val cy = r[1] + r[3] / 2
        drawOval(Color(if (s == 6) 0xFF2F7A5E else 0xFF8E3B2B).copy(alpha = 0.85f), Offset(cx - r[2] * 0.42f, cy - r[3] * 0.42f), Size(r[2] * 0.84f, r[3] * 0.84f))
        drawStones(cx, cy - cell * 0.05f, board[s], cell * 0.085f, cell * 0.30f)
        val text = NativeHolder.text
        text.draw(drawContext.canvas.nativeCanvas, "${board[s]}", cx, cy + r[3] * 0.30f, cell * 0.30f, android.graphics.Color.argb(235, 255, 245, 220))
    }
}

private object NativeHolder {
    val text = com.loomy.yiqu.ui.common.NativeText()
}

@Composable
fun KalahScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { KalahController(level, lan) }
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
            delay(340)
            c.ai.chooseMove(snapshot, 1)
        }
        c.thinking = false
        if (mv >= 0 && c.result == null && c.turn == 1) c.applyAiMove(mv)
    }
    val res = c.result
    GameFrame(
        title = "播棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "下方" else "上方"} 6 坑 · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执下方 6 坑 · 每坑 4 子",
        accent = KALAH_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFFF4E2), Color(0xFFF5E3C6), Color(0xFFE9D0A8))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = KALAH_ACCENT; statusText = "对局结束 · ${if (res == c.mySide) "你获胜" else if (res == 2) "平局" else if (lan != null) "对手获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.turn == c.mySide -> { dotColor = Color(0xFFB0642F); statusText = "轮到你了：点${if (c.mySide == 0) "下方" else "上方"}一个坑播种" }
                lan != null -> { dotColor = Color(0xFF2B3A55); statusText = "等待对手播种…" }
                else -> { dotColor = Color(0xFF2B3A55); statusText = "电脑播种中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            KalahBoardView(
                board = c.board,
                enabled = !c.thinking && res == null && c.turn == c.mySide,
                lastPit = c.lastPit,
                onTap = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "轮到谁，就选自己一侧任意一个有子的坑，把其中的石子按逆时针顺序一颗颗播进后面的坑（经过对方仓时跳过）。最后一颗落进自己的「仓」可再走一次；落进自己原本空着的坑，就把对面坑里的石子连同这颗一起收进自己的仓。一方 6 个坑全空时结束，仓里石子多者胜。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(KALAH_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：随便挑坑播，偶尔会送分。"
                    2 -> "初级：能看见一步吃子，但算不深。"
                    3 -> "中级：会算连走与吃子，需要认真下。"
                    4 -> "高级：算得较深，擅长设局抢大仓。"
                    else -> "大师：全盘深算，每一颗石子都算得清清楚楚。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text("提示：右侧的坑离自己的仓最近；把石子播进自己空坑的「对面」是抢子的好办法。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = KALAH_ACCENT, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = KALAH_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = KALAH_ACCENT, onClick = { c.restart() },
                    modifier = Modifier.weight(1.2f), filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                val title = when {
                    res == 2 -> "平局"
                    res == c.mySide -> "你赢了！"
                    lan != null -> "惜败"
                    else -> "电脑获胜"
                }
                val msg = if (res == 2) "双方仓里石子一样多。"
                else if (lan != null) "联机对战 · 下方 ${c.board[6]} : 上方 ${c.board[13]} · 对手：${lan.peerName}"
                else "你 ${c.board[6]} : ${c.board[13]} 电脑 · 再来一局？"
                OverlayScrim {
                    ResultOverlay(visible = true, title = title, message = msg, accent = KALAH_ACCENT, onRestart = { c.restart() }, onHome = onBack)
                }
            }
        },
    )
}