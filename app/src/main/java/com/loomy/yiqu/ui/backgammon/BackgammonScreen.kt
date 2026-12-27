package com.loomy.yiqu.ui.backgammon

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.backgammon.Backgammon
import com.loomy.yiqu.game.backgammon.BackgammonAI
import com.loomy.yiqu.game.backgammon.BgState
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

private val BG_ACCENT = Color(0xFF7A3B2E)

class BgController(val level: Int, val lan: LanSession? = null, seed: Long = System.nanoTime()) {
    val mySide: Int = if (lan == null) 0 else lan.mySide
    var state by mutableStateOf(Backgammon.initial())
    var turn by mutableStateOf(0)
    var dice by mutableStateOf(listOf<Int>())          // 本回合还没用掉的骰子
    var rolled by mutableStateOf(listOf<Int>())        // 本回合掷出的两颗骰子（显示用）
    var selected by mutableStateOf(-1)
    var options by mutableStateOf(listOf<Pair<Int, Int>>())  // (目标, 骰子)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<Int?>(null)
    var notice by mutableStateOf("")
    var awaitingRoll by mutableStateOf(true)
    var aiTick by mutableStateOf(0)
    var moveCount by mutableStateOf(0)

    val ai = BackgammonAI(level, seed)
    private val rng = Random(seed + 5)

    private fun myBar(s: BgState = state): Int = if (mySide == 0) s.barP else s.barA
    private fun myOff(s: BgState = state): Int = if (mySide == 0) s.offP else s.offA
    private fun oppBar(s: BgState = state): Int = if (mySide == 0) s.barA else s.barP
    private fun oppOff(s: BgState = state): Int = if (mySide == 0) s.offA else s.offP
    private fun mine(s: BgState, i: Int): Boolean = if (mySide == 0) s.pts[i] > 0 else s.pts[i] < 0

    val myOffCount: Int get() = myOff()
    val myBarCount: Int get() = myBar()
    val oppOffCount: Int get() = oppOff()
    val oppBarCount: Int get() = oppBar()

    fun reset() {
        state = Backgammon.initial(); turn = 0; dice = emptyList(); rolled = emptyList()
        selected = -1; options = emptyList(); thinking = false; result = null; notice = ""
        awaitingRoll = (mySide == 0); aiTick = 0; moveCount = 0
        pendingDelay = 0
    }

    private fun rollPair(): List<Int> = listOf(1 + rng.nextInt(6), 1 + rng.nextInt(6))

    fun rollDice() {
        if (result != null || turn != mySide || thinking || !awaitingRoll) return
        awaitingRoll = false
        val r = rollPair()
        // 联机：把掷出的两颗骰子同步给对面（1000 + a*10 + b）
        if (lan != null) lan.sendMove(1000 + r[0] * 10 + r[1])
        applyRoll(r[0], r[1])
    }

    private fun applyRoll(a: Int, b: Int) {
        rolled = listOf(a, b)
        dice = if (a == b) listOf(a, a, a, a) else listOf(a, b)
        selected = -1
        options = emptyList()
        Juice.tap()
        notice = ""
        if (!hasAnyMove()) {
            notice = "掷出 $a、$b，无子可走 → 让手"
            endTurn(700)
        } else if (myBar() > 0) {
            notice = "有棋子在板点，先点中间板点让它们入场"
        }
    }

    private fun hasAnyMove(): Boolean {
        if (myBar() > 0) return dice.any { Backgammon.targetFor(state, mySide, Backgammon.BAR, it) != Backgammon.ILL }
        return dice.any { d -> Backgammon.singleMoves(state, mySide, d).isNotEmpty() }
    }

    private fun toAi(delayMs: Int = 0) {
        turn = 1
        pendingDelay = delayMs
        aiTick++
    }

    /** 本机这一手走完 / 让手后换边：单机 → 交给电脑；联机 → 换给对手。 */
    private fun endTurn(delayMs: Int = 0) {
        if (lan != null) {
            turn = 1 - turn
            awaitingRoll = (turn == mySide)
        } else {
            toAi(delayMs)
        }
    }

    var pendingDelay = 0

    fun tapPoint(i: Int) {
        if (thinking || result != null || turn != mySide || dice.isEmpty()) return
        if (i == Backgammon.BAR) {
            if (myBar() <= 0) return
            selectSource(Backgammon.BAR)
            return
        }
        if (myBar() > 0) {
            notice = "必须先把板点上的棋子入场"
            Juice.invalid()
            return
        }
        // 点目标
        if (selected >= 0) {
            val hit = options.firstOrNull { it.first == i }
            if (hit != null) {
                applyPlayerMove(selected, hit.second)
                return
            }
        }
        if (mine(state, i)) {
            selectSource(i)
        } else {
            selected = -1; options = emptyList()
        }
    }

    private fun selectSource(from: Int) {
        val opts = ArrayList<Pair<Int, Int>>()
        for (d in dice.distinct()) {
            val t = Backgammon.targetFor(state, mySide, from, d)
            if (t != Backgammon.ILL) opts.add(t to d)
        }
        if (opts.isEmpty()) {
            notice = if (Backgammon.canBearOff(state, mySide)) "这枚棋子现在不能移离" else "这颗棋子走不了"
            Juice.invalid()
            selected = -1; options = emptyList()
            return
        }
        selected = from
        options = opts
        Juice.tap()
    }

    fun tapBearOff() {
        if (selected < 0) return
        val hit = options.firstOrNull { it.first == Backgammon.OFF }
        if (hit != null) applyPlayerMove(selected, hit.second)
        else {
            notice = "还不能移离：要么点数不对，要么还有棋子在更外面的点位"
            Juice.invalid()
        }
    }

    private fun applyPlayerMove(from: Int, die: Int, remote: Boolean = false) {
        val before = state
        state = Backgammon.applyMove(state, mySide, from, die)
        moveCount++
        selected = -1; options = emptyList()
        val used = dice.indexOfFirst { it == die }
        dice = if (used >= 0) dice.filterIndexed { idx, _ -> idx != used } else dice
        val lone = if (mySide == 0) 1 else -1
        val hit = (from != Backgammon.BAR && before.pts[from] == lone && oppBar(state) > oppBar(before))
        if (myOff(state) > myOff(before)) Juice.capture() else if (hit) Juice.capture() else Juice.place()
        notice = when {
            myOff(state) > myOff(before) -> "移离一枚棋子！已到家 ${myOff(state)}/15"
            hit -> "击中了对方的孤子！它被送去板点"
            else -> ""
        }
        if (lan != null && !remote) lan.sendMove(from * 10 + die)
        val r = Backgammon.result(state)
        if (r != -1) {
            result = r
            if (r == mySide) Juice.win() else Juice.lose()
            return
        }
        if (dice.isEmpty() || !hasAnyMove()) {
            if (dice.isNotEmpty()) notice = "剩下的点数走不了了 → 换${if (lan != null) "对手" else "电脑"}"
            endTurn(450)
        }
    }

    /** 联机：接到对方掷出的骰子（两颗）。 */
    fun applyRemoteRoll(a: Int, b: Int) {
        if (result != null || turn == mySide) return
        if (a !in 1..6 || b !in 1..6) return
        applyRoll(a, b)
    }

    /** 联机：接到对方的一步走子（from*10 + die）。 */
    fun applyRemoteMove(code: Int) {
        if (result != null || turn == mySide) return
        val from = code / 10
        val die = code % 10
        if (die !in dice) return
        if (Backgammon.targetFor(state, 1 - mySide, from, die) == Backgammon.ILL) return
        applyPlayerMove(from, die, remote = true)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = mySide
            Juice.win()
        }
        notice = ""
    }

    suspend fun aiTurn() {
        if (lan != null || result != null) return
        thinking = true
        if (pendingDelay > 0) delay(pendingDelay.toLong()) else delay(420)
        val r = rollPair()
        rolled = r
        val list = if (r[0] == r[1]) listOf(r[0], r[0], r[0], r[0]) else r
        Juice.tap()
        delay(300)
        val ns = withContext(Dispatchers.Default) { ai.choose(state, list) }
        val changed = ns.pts.contentHashCode() != state.pts.contentHashCode() || ns.offA != state.offA || ns.barP != state.barP
        state = ns
        moveCount++
        if (changed) Juice.place()
        notice = if (changed) "电脑掷出 ${r[0]}、${r[1]} 并走棋" else "电脑掷出 ${r[0]}、${r[1]}，无子可走"
        thinking = false
        val res = Backgammon.result(state)
        if (res != -1) { result = res; Juice.lose(); return }
        turn = 0
        awaitingRoll = true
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

private class BgGeom(w: Float, h: Float) {
    val ox = w * 0.015f
    val bw = w - ox * 2f
    val bh = h
    val mid = h * 0.53f          // 中线（板点条带的下沿）
    val barTop = h * 0.455f
    val barBottom = h * 0.545f
    val colW = bw / 12f
    val r = minOf(colW * 0.42f, h * 0.048f)
    fun cx(col: Int): Float = ox + (col + 0.5f) * colW
    /** 底行柱 c（0..11 左→右）对应 index 11-c；顶行柱 c 对应 index 12+c。 */
    fun bottomIndex(col: Int) = 11 - col
    fun topIndex(col: Int) = 12 + col
}

@Composable
private fun BgBoardView(
    state: BgState,
    selected: Int,
    options: List<Pair<Int, Int>>,
    enabled: Boolean,
    onTapPoint: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, state, selected) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { p ->
                        val g = BgGeom(size.width.toFloat(), size.height.toFloat())
                        // 板点（中间条带）
                        if (p.x > g.ox + g.colW * 5.6f && p.x < g.ox + g.colW * 6.4f && p.y > g.barTop && p.y < g.barBottom) {
                            onTapPoint(Backgammon.BAR); return@detectTapGestures
                        }
                        val col = ((p.x - g.ox) / g.colW).toInt().coerceIn(0, 11)
                        if (p.y > g.barBottom) onTapPoint(g.bottomIndex(col))
                        else if (p.y < g.barTop) onTapPoint(g.topIndex(col))
                    }
                },
        ) {
            val g = BgGeom(size.width, size.height)
            // 底板
            drawRect(Brush.verticalGradient(listOf(Color(0xFF7B4B2A), Color(0xFF5C361D))), Offset(g.ox, 0f), Size(g.bw, g.bh))
            // 棋位三角形
            for (col in 0..11) {
                val cx = g.cx(col)
                val light = (col % 2 == 0)
                val colTop = if (light) Color(0xFFF3E2C2) else Color(0xFF2C5F4E)
                val colBot = if (light) Color(0xFFEBD5AC) else Color(0xFF275547)
                // 顶行（向下三角）
                val tp = Path().apply {
                    moveTo(cx - g.colW * 0.46f, 0f)
                    lineTo(cx + g.colW * 0.46f, 0f)
                    lineTo(cx, g.bh * 0.42f)
                    close()
                }
                drawPath(tp, colTop)
                // 底行（向上三角）
                val bp = Path().apply {
                    moveTo(cx - g.colW * 0.46f, g.bh)
                    lineTo(cx + g.colW * 0.46f, g.bh)
                    lineTo(cx, g.bh * 0.58f)
                    close()
                }
                drawPath(bp, colBot)
            }
            // 中线板条
            drawRect(Color(0xFF3A2415), Offset(g.ox, g.barTop), Size(g.bw, g.barBottom - g.barTop))
            // 选中 / 可走目标
            if (selected == Backgammon.BAR) {
                drawRect(Color(0xFFFFD54F).copy(alpha = 0.6f), Offset(g.ox + g.colW * 5.6f, g.barTop), Size(g.colW * 0.8f, g.barBottom - g.barTop))
            } else if (selected >= 0) {
                drawCircle(Color(0xFFFFD54F), g.r * 1.25f, checkerCenter(g, selected, 0), style = Stroke(g.r * 0.18f))
            }
            for ((t, _) in options) {
                if (t == Backgammon.OFF) continue
                val c = pointTip(g, t)
                drawCircle(Color(0xFF39C96B).copy(alpha = 0.85f), g.r * 0.38f, c)
            }
            // 棋子
            for (i in 0..23) {
                val cnt = state.pts[i]
                if (cnt == 0) continue
                drawCheckers(g, i, cnt)
            }
            // 板点上的棋子
            if (state.barA > 0) {
                for (k in 0 until state.barA) {
                    drawChecker(g, g.ox + g.colW * 5.72f, g.barTop + g.r + k * g.r * 1.9f, false)
                }
            }
            if (state.barP > 0) {
                for (k in 0 until state.barP) {
                    drawChecker(g, g.ox + g.colW * 6.28f, g.barBottom - g.r - k * g.r * 1.9f, true)
                }
            }
        }
    }
}

private fun pointTip(g: BgGeom, idx: Int): Offset {
    // 该 index 所在三角的尖端（靠近中线）
    return if (idx <= 11) {
        val col = 11 - idx
        Offset(g.cx(col), g.bh * 0.58f)
    } else {
        val col = idx - 12
        Offset(g.cx(col), g.bh * 0.42f)
    }
}

private fun checkerCenter(g: BgGeom, idx: Int, k: Int): Offset {
    val col = if (idx <= 11) 11 - idx else idx - 12
    return if (idx <= 11) Offset(g.cx(col), g.bh - g.r - k * g.r * 1.9f)
    else Offset(g.cx(col), g.r + k * g.r * 1.9f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckers(g: BgGeom, idx: Int, cnt: Int) {
    val n = abs(cnt)
    val player = cnt > 0
    val shown = minOf(n, 5)
    for (k in 0 until shown) {
        val c = checkerCenter(g, idx, k)
        drawChecker(g, c.x, c.y, player)
    }
    if (n > 5) {
        val c = checkerCenter(g, idx, 2)
        drawCircle(Color.White, g.r * 0.9f, c)
        val text = com.loomy.yiqu.ui.common.NativeText()
        text.draw(
            drawContext.canvas.nativeCanvas, "$n", c.x, c.y, g.r * 1.1f,
            android.graphics.Color.rgb(40, 30, 20),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChecker(g: BgGeom, cx: Float, cy: Float, player: Boolean) {
    drawCircle(Color.Black.copy(alpha = 0.25f), g.r, Offset(cx + g.r * 0.08f, cy + g.r * 0.10f))
    if (player) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE2D5BE)), center = Offset(cx - g.r * 0.3f, cy - g.r * 0.3f), radius = g.r * 1.6f), g.r, Offset(cx, cy))
        drawCircle(Color(0xFF9C7B4D).copy(alpha = 0.8f), g.r, Offset(cx, cy), style = Stroke(g.r * 0.14f))
    } else {
        drawCircle(Brush.radialGradient(listOf(Color(0xFF5C6B7E), Color(0xFF1C2531)), center = Offset(cx - g.r * 0.3f, cy - g.r * 0.3f), radius = g.r * 1.6f), g.r, Offset(cx, cy))
        drawCircle(Color(0xFF0E1620).copy(alpha = 0.8f), g.r, Offset(cx, cy), style = Stroke(g.r * 0.14f))
    }
}

private fun abs(v: Int) = if (v < 0) -v else v

@Composable
fun BackgammonScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { BgController(level, lan) }
    BackHandler { onBack() }

    LanEventEffect(lan) { ev ->
        when {
            ev == EVENT_RESIGN -> c.peerResigned("对方认输")
            ev == EVENT_LEAVE -> c.peerResigned("对方离开了房间")
            ev == EVENT_RESTART -> c.reset()
            ev >= 1000 -> c.applyRemoteRoll((ev - 1000) / 10, (ev - 1000) % 10)
            ev >= 0 -> c.applyRemoteMove(ev)
        }
    }

    LaunchedEffect(c.aiTick) {
        if (lan != null || c.aiTick == 0) return@LaunchedEffect
        c.aiTurn()
    }

    val res = c.result
    GameFrame(
        title = "印度双陆棋",
        subtitle = if (lan != null) "联机 · 你执${if (c.mySide == 0) "白" else "黑"} · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · 你执白（顺时针归营 · 1→24 反向）",
        accent = BG_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFBF1E2), Color(0xFFF2DFC6), Color(0xFFE7CDAC))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = BG_ACCENT; statusText = "对局结束 · ${if (res == c.mySide) "你获胜" else if (lan != null) "对手获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑掷骰、走棋中…" }
                c.turn == c.mySide && c.awaitingRoll -> { dotColor = Color(0xFFF0E6D0); statusText = "你的回合 · 点下方「🎲 掷骰子」" }
                c.turn == c.mySide && c.dice.isNotEmpty() -> {
                    dotColor = Color(0xFFF0E6D0)
                    statusText = "掷出 ${c.rolled.joinToString("、")} · 剩下 ${c.dice.joinToString("、")} 可用"
                }
                lan != null -> { dotColor = Color(0xFFF0E6D0); statusText = "等待对手掷骰、走棋…" }
                else -> { dotColor = Color(0xFFF0E6D0); statusText = "你的回合" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            BgBoardView(
                state = c.state, selected = c.selected, options = c.options,
                enabled = !c.thinking && res == null && c.turn == c.mySide && c.dice.isNotEmpty(),
                onTapPoint = { c.tapPoint(it) }, modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount + 1} 步", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "24 个棋位、双方各 15 子。掷两颗骰子，按点数把棋子沿箭头方向前进（可走两枚不同棋子，也可同一枚连走两次）；掷出双数可走四次。落点若是对方孤子，就把它打到中间的「板点」（之后必须掷骰让它重新入场）；对方有 2 子以上的点不能落。全部棋子进入自家内盘（1~6 点）后可以按点数「移离」，先移完 15 子者胜。",
                fontSize = 12.sp, color = Palette.Ink, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("你：已归营 ${c.myOffCount}/15 · 板点 ${c.myBarCount}　　${if (lan != null) "对手" else "电脑"}：已归营 ${c.oppOffCount}/15 · 板点 ${c.oppBarCount}", fontSize = 12.sp, color = Palette.InkSoft, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(BG_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：电脑随便走一步。"
                    2 -> "初级：会挑几步看得见的实惠走法。"
                    3 -> "中级：懂得归营与打孤子，会看局面。"
                    4 -> "高级：算得较深，知道什么时候该冒险。"
                    else -> "大师：每一步都算到最有利的结果，很难赢。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("操作：轮到你时先点「🎲 掷骰子」，再点自己的棋子 → 点绿色标记的落点；可以移离时下方会出现「移离」按钮。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (c.options.any { it.first == Backgammon.OFF }) {
                    SmallActionButton(
                        text = "移离", accent = BG_ACCENT, onClick = { c.tapBearOff() },
                        modifier = Modifier.fillMaxWidth(), filled = true,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallActionButton(
                        text = "🎲 掷骰子", accent = BG_ACCENT, onClick = { c.rollDice() },
                        enabled = res == null && !c.thinking && c.turn == c.mySide && c.awaitingRoll,
                        modifier = Modifier.weight(1.3f), filled = true,
                    )
                    SmallActionButton(
                        text = "认输", accent = BG_ACCENT, onClick = { c.resign() },
                        enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = if (lan != null) "新开" else "重开", accent = BG_ACCENT, onClick = { c.restart() },
                        modifier = Modifier.weight(0.9f),
                    )
                }
            }
        },
        overlay = {
            if (res != null) {
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = if (res == c.mySide) "你赢了！" else if (lan != null) "惜败" else "电脑获胜",
                        message = if (res == c.mySide) (if (lan != null) "联机对战 · 对手：${lan.peerName}" else "15 枚棋子全部归营，漂亮！")
                        else if (lan != null) "联机对战 · 再来一局翻盘吧！" else "电脑先把 15 枚棋子移离了棋盘，再来一局吧。",
                        accent = BG_ACCENT, onRestart = { c.restart() }, onHome = onBack,
                    )
                }
            }
        },
    )
}
