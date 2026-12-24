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
import androidx.compose.material3.Text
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
import com.loomy.yiqu.ui.common.GameFrame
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

class BgController(val level: Int, seed: Long = System.nanoTime()) {
    var state by mutableStateOf(Backgammon.initial())
    var turn by mutableStateOf(0)
    var dice by mutableStateOf(listOf<Int>())          // 玩家本回合还没用掉的骰子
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

    fun reset() {
        state = Backgammon.initial(); turn = 0; dice = emptyList(); rolled = emptyList()
        selected = -1; options = emptyList(); thinking = false; result = null; notice = ""
        awaitingRoll = true; aiTick = 0; moveCount = 0
    }

    private fun rollPair(): List<Int> = listOf(1 + rng.nextInt(6), 1 + rng.nextInt(6))

    fun rollDice() {
        if (result != null || turn != 0 || thinking || !awaitingRoll) return
        awaitingRoll = false
        val r = rollPair()
        rolled = r
        dice = if (r[0] == r[1]) listOf(r[0], r[0], r[0], r[0]) else r
        selected = -1
        options = emptyList()
        Juice.tap()
        notice = ""
        if (!hasAnyMove()) {
            notice = "掷出 ${r[0]}、${r[1]}，无子可走 → 让手"
            toAi(700)
        } else if (state.barP > 0) {
            notice = "有棋子在板点，先点中间板点让它们入场"
        }
    }

    private fun hasAnyMove(): Boolean {
        if (state.barP > 0) return dice.any { Backgammon.targetFor(state, 0, Backgammon.BAR, it) != Backgammon.ILL }
        return dice.any { d -> Backgammon.singleMoves(state, 0, d).isNotEmpty() }
    }

    private fun toAi(delayMs: Int = 0) {
        turn = 1
        pendingDelay = delayMs
        aiTick++
    }

    var pendingDelay = 0

    fun tapPoint(i: Int) {
        if (thinking || result != null || turn != 0 || dice.isEmpty()) return
        if (i == Backgammon.BAR) {
            if (state.barP <= 0) return
            selectSource(Backgammon.BAR)
            return
        }
        if (state.barP > 0) {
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
        if (state.pts[i] > 0) {
            selectSource(i)
        } else {
            selected = -1; options = emptyList()
        }
    }

    private fun selectSource(from: Int) {
        val opts = ArrayList<Pair<Int, Int>>()
        for (d in dice.distinct()) {
            val t = Backgammon.targetFor(state, 0, from, d)
            if (t != Backgammon.ILL) opts.add(t to d)
        }
        if (opts.isEmpty()) {
            notice = if (Backgammon.canBearOff(state, 0)) "这枚棋子现在不能移离" else "这颗棋子走不了"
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

    private fun applyPlayerMove(from: Int, die: Int) {
        val before = state
        state = Backgammon.applyMove(state, 0, from, die)
        moveCount++
        selected = -1; options = emptyList()
        val used = dice.indexOfFirst { it == die }
        dice = if (used >= 0) dice.filterIndexed { idx, _ -> idx != used } else dice
        val hit = (from != Backgammon.BAR && before.pts[from] == 1 && state.barA > before.barA)
        if (state.offP > before.offP) Juice.capture() else if (hit) Juice.capture() else Juice.place()
        notice = when {
            state.offP > before.offP -> "移离一枚棋子！已到家 ${state.offP}/15"
            hit -> "击中了对方的孤子！它被送去板点"
            else -> ""
        }
        val r = Backgammon.result(state)
        if (r != -1) { result = r; Juice.win(); return }
        if (dice.isEmpty() || !hasAnyMove()) {
            if (dice.isNotEmpty()) notice = "剩下的点数走不了了 → 换电脑"
            toAi(450)
        }
    }

    suspend fun aiTurn() {
        if (result != null) return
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
        if (result == null) { result = 1; Juice.lose() }
        notice = ""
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
fun BackgammonScreen(level: Int, onBack: () -> Unit) {
    val c = remember(level) { BgController(level) }
    BackHandler { onBack() }

    LaunchedEffect(c.aiTick) {
        if (c.aiTick == 0) return@LaunchedEffect
        c.aiTurn()
    }

    val res = c.result
    GameFrame(
        title = "印度双陆棋",
        subtitle = "难度 ${levelLabel(level)} · 你执白（顺时针归营 · 1→24 反向）",
        accent = BG_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFBF1E2), Color(0xFFF2DFC6), Color(0xFFE7CDAC))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = BG_ACCENT; statusText = "对局结束 · ${if (res == 0) "你获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑掷骰、走棋中…" }
                c.turn == 0 && c.awaitingRoll -> { dotColor = Color(0xFFF0E6D0); statusText = "你的回合 · 点下方「🎲 掷骰子」" }
                c.turn == 0 && c.dice.isNotEmpty() -> {
                    dotColor = Color(0xFFF0E6D0)
                    statusText = "掷出 ${c.rolled.joinToString("、")} · 剩下 ${c.dice.joinToString("、")} 可用"
                }
                else -> { dotColor = Color(0xFFF0E6D0); statusText = "你的回合" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            BgBoardView(
                state = c.state, selected = c.selected, options = c.options,
                enabled = !c.thinking && res == null && c.turn == 0 && c.dice.isNotEmpty(),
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
            Text("你：已归营 ${c.state.offP}/15 · 板点 ${c.state.barP}　　电脑：已归营 ${c.state.offA}/15 · 板点 ${c.state.barA}", fontSize = 12.sp, color = Palette.InkSoft, fontWeight = FontWeight.Medium)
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
                        enabled = res == null && !c.thinking && c.turn == 0 && c.awaitingRoll,
                        modifier = Modifier.weight(1.3f), filled = true,
                    )
                    SmallActionButton(
                        text = "认输", accent = BG_ACCENT, onClick = { c.resign() },
                        enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = "重开", accent = BG_ACCENT, onClick = { c.reset() },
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
                        title = if (res == 0) "你赢了！" else "电脑获胜",
                        message = if (res == 0) "15 枚棋子全部归营，漂亮！" else "电脑先把 15 枚棋子移离了棋盘，再来一局吧。",
                        accent = BG_ACCENT, onRestart = { c.reset() }, onHome = onBack,
                    )
                }
            }
        },
    )
}
