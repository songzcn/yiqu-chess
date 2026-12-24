package com.loomy.yiqu.ui.aero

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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.aero.Aero
import com.loomy.yiqu.game.aero.AeroAI
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.NativeText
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

private val AERO_ACCENT = Color(0xFFC9412F)
private val RING_COLORS = arrayOf(Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFFF2B01E), Color(0xFFD84343))

class AeroController(val level: Int, seed: Long = System.nanoTime()) {
    var planes by mutableStateOf(IntArray(8) { -1 })
    var turn by mutableStateOf(0)
    var dice by mutableStateOf(0)
    var legal by mutableStateOf(IntArray(0))
    var notice by mutableStateOf("")
    var result by mutableStateOf<Int?>(null)
    var thinking by mutableStateOf(false)
    var aiTick by mutableStateOf(0)
    var awaitingRoll by mutableStateOf(true)
    var streak by mutableStateOf(0)
    var lastMoved by mutableStateOf(-1)
    var moveCount by mutableStateOf(0)

    val ai = AeroAI(level, seed)
    private val rng = Random(seed + 17)

    fun reset() {
        planes = IntArray(8) { -1 }
        turn = 0; dice = 0; legal = IntArray(0); notice = ""; result = null
        thinking = false; aiTick = 0; awaitingRoll = true; streak = 0; lastMoved = -1; moveCount = 0
    }

    fun rollForPlayer() {
        if (result != null || turn != 0 || thinking || !awaitingRoll) return
        awaitingRoll = false
        val d = 1 + rng.nextInt(6)
        dice = d
        streak = if (d == 6) streak + 1 else 0
        Juice.tap()
        if (d == 6 && streak >= 3) {
            notice = "连续掷出三个 6，本轮作废，轮到电脑"
            streak = 0
            legal = IntArray(0)
            toAi()
            return
        }
        legal = Aero.legal(planes, 0, d)
        if (legal.isEmpty()) {
            notice = "掷出 $d 点，没有飞机可以走 → 让手"
            toAi()
        } else {
            notice = if (d == 6) "掷出 6！可以起飞 / 前进，走完还能再掷一次" else "掷出 $d 点，点一架发光的飞机"
        }
    }

    private fun toAi() {
        turn = 1
        aiTick++
    }

    fun tapPlane(k: Int) {
        if (thinking || result != null || turn != 0) return
        if (!legal.contains(k)) {
            notice = "这架飞机现在不能走"
            Juice.invalid()
            return
        }
        val before = planes
        val np = Aero.apply(planes, 0, k, dice)
        if ((0 until 8).any { before[it] >= 0 && np[it] < 0 }) Juice.capture() else Juice.place()
        planes = np
        lastMoved = k
        moveCount++
        legal = IntArray(0)
        if (checkResult()) return
        if (dice == 6) {
            notice = "掷出 6，再掷一次！点「掷骰子」继续"
            awaitingRoll = true
        } else {
            streak = 0
            toAi()
        }
    }

    private fun checkResult(): Boolean {
        val r = Aero.result(planes)
        if (r != -1) {
            result = r
            if (r == 0) Juice.win() else Juice.lose()
            return true
        }
        return false
    }

    /** 电脑回合（在协程里调用，内部有 delay）。 */
    suspend fun aiTurn() {
        if (result != null) return
        thinking = true
        var aiStreak = 0
        var guard = 0
        delay(420)
        while (result == null && guard++ < 12) {
            val d = 1 + rng.nextInt(6)
            dice = d
            aiStreak = if (d == 6) aiStreak + 1 else 0
            if (d == 6 && aiStreak >= 3) {
                notice = "电脑连续掷出三个 6，本轮作废"
                aiStreak = 0
                break
            }
            val k = ai.choose(planes, d)
            if (k < 0) {
                notice = "电脑掷出 $d 点，无棋可走"
                break
            }
            delay(260)
            val before = planes
            val np = Aero.apply(planes, 1, k, d)
            if ((0 until 8).any { before[it] >= 0 && np[it] < 0 }) Juice.capture() else Juice.place()
            planes = np
            lastMoved = 4 + k
            moveCount++
            notice = "电脑掷出 $d 点，${if (np[4 + k] == Aero.FINISH) "一架飞机到家了！" else "前进了一架飞机"}"
            if (checkResult()) break
            if (d != 6) break
            delay(380)
        }
        thinking = false
        if (result == null) {
            turn = 0
            streak = 0
            awaitingRoll = true
        }
    }

    fun resign() {
        if (result == null) {
            result = 1
            Juice.lose()
        }
        notice = ""
    }
}

private class AeroGeom(w: Float, h: Float) {
    val side = minOf(w, h)
    val ox = (w - side) / 2f
    val oy = (h - side) / 2f
    val m = side * 0.085f
    val step = (side - 2 * m) / 13f

    /** 绝对格号 0..51 → 中心坐标（相对 w,h）。 */
    fun cellCenter(t: Int): Offset {
        val s = t / 13
        val k = t % 13
        val pos = (k + 0.5f) * step
        return when (s) {
            0 -> Offset(ox + m + pos, oy + m)
            1 -> Offset(ox + side - m, oy + m + pos)
            2 -> Offset(ox + side - m - pos, oy + side - m)
            else -> Offset(ox + m, oy + side - m - pos)
        }
    }

    /** 玩家 / 电脑的终点跑道 6 格中心。 */
    fun homeCenter(sideIdx: Int, k: Int): Offset {
        return if (sideIdx == 0) {
            // 玩家：棋盘下方内侧，从右往左
            Offset(ox + side * (0.85f - k * 0.115f), oy + side * 0.80f)
        } else {
            Offset(ox + side * (0.15f + k * 0.115f), oy + side * 0.20f)
        }
    }

    fun hitCell(x: Float, y: Float): Int {
        var best = -1
        var bd = Float.MAX_VALUE
        for (t in 0 until 52) {
            val c = cellCenter(t)
            val d = (c.x - x) * (c.x - x) + (c.y - y) * (c.y - y)
            if (d < bd) { bd = d; best = t }
        }
        return if (bd < (step * 0.5f) * (step * 0.5f)) best else -1
    }
}

@Composable
private fun AeroBoardView(
    planes: IntArray,
    legal: IntArray,
    dice: Int,
    awaitingRoll: Boolean,
    enabled: Boolean,
    onTapPlane: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, planes.contentHashCode()) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { p ->
                        val g = AeroGeom(size.width.toFloat(), size.height.toFloat())
                        // 点击飞机：取最近的玩家飞机，且该飞机在 legal 中
                        var best = -1
                        var bd = Float.MAX_VALUE
                        for (k in 0 until 4) {
                            val pos = planeOffset(g, planes, 0, k)
                            val d = (pos.x - p.x) * (pos.x - p.x) + (pos.y - p.y) * (pos.y - p.y)
                            if (d < bd) { bd = d; best = k }
                        }
                        if (best >= 0 && bd < (g.step * 0.9f) * (g.step * 0.9f)) onTapPlane(best)
                    }
                },
        ) {
            val g = AeroGeom(size.width, size.height)
            // 底板
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFFFFF8EC), Color(0xFFF8EAD0))),
                topLeft = Offset(g.ox, g.oy), size = Size(g.side, g.side),
                cornerRadius = CornerRadius(g.side * 0.06f, g.side * 0.06f),
            )
            // 环形跑道格
            for (t in 0 until 52) {
                val c = g.cellCenter(t)
                val col = RING_COLORS[Aero.color(t)]
                val s = g.step * 0.84f
                drawRoundRect(col.copy(alpha = 0.85f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * 0.25f, s * 0.25f))
                drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(c.x - s / 2, c.y - s / 2), Size(s, s), CornerRadius(s * 0.25f, s * 0.25f), style = Stroke(g.step * 0.03f))
            }
            // 起飞点标记
            for (s in 0..1) {
                val c = g.cellCenter(Aero.start(s))
                text.draw(drawContext.canvas.nativeCanvas, "起", c.x, c.y, g.step * 0.5f, android.graphics.Color.argb(235, 255, 255, 255))
            }
            // 终点跑道（玩家：下方红格；电脑：上方蓝格）
            for (k in 0 until 6) {
                val c0 = g.homeCenter(0, k)
                val c1 = g.homeCenter(1, k)
                val s0 = g.step * 0.78f
                drawRoundRect(Color(0xFFD84343).copy(alpha = 0.85f), Offset(c0.x - s0 / 2, c0.y - s0 / 2), Size(s0, s0), CornerRadius(s0 * 0.25f, s0 * 0.25f))
                drawRoundRect(Color(0xFF1E88E5).copy(alpha = 0.85f), Offset(c1.x - s0 / 2, c1.y - s0 / 2), Size(s0, s0), CornerRadius(s0 * 0.25f, s0 * 0.25f))
            }
            // 机场（待起飞区）
            val dock0 = Offset(g.ox + g.side * 0.20f, g.oy + g.side * 0.80f)
            val dock1 = Offset(g.ox + g.side * 0.80f, g.oy + g.side * 0.20f)
            drawRoundRect(Color(0x22D84343), Offset(dock0.x - g.step * 0.9f, dock0.y - g.step * 0.9f), Size(g.step * 1.8f, g.step * 1.8f), CornerRadius(g.step * 0.4f, g.step * 0.4f))
            drawRoundRect(Color(0x221E88E5), Offset(dock1.x - g.step * 0.9f, dock1.y - g.step * 0.9f), Size(g.step * 1.8f, g.step * 1.8f), CornerRadius(g.step * 0.4f, g.step * 0.4f))

            // 飞机
            for (sideIdx in 0..1) {
                for (k in 0 until 4) {
                    val pos = planeOffset(g, planes, sideIdx, k)
                    val active = sideIdx == 0 && legal.contains(k) && enabled
                    val col = if (sideIdx == 0) Color(0xFFD84343) else Color(0xFF1E88E5)
                    val r = g.step * 0.36f
                    if (active) drawCircle(Color(0xFFFFD54F), r * 1.35f, pos)
                    drawCircle(col, r, pos)
                    drawCircle(Color.White, r * 0.36f, pos)
                    if (planes[sideIdx * 4 + k] == Aero.FINISH) {
                        drawCircle(Color(0xFFFFD54F), r * 1.2f, pos, style = Stroke(g.step * 0.07f))
                    }
                }
            }
            // 中央文字：骰子点数
            val cx = g.ox + g.side * 0.5f
            val cy = g.oy + g.side * 0.44f
            if (dice > 0 || awaitingRoll) {
                drawRoundRect(Color(0xFFFFFFFF).copy(alpha = 0.92f), Offset(cx - g.side * 0.075f, cy - g.side * 0.075f), Size(g.side * 0.15f, g.side * 0.15f), CornerRadius(g.side * 0.03f, g.side * 0.03f))
                drawRoundRect(Color(0xFF6B4A2B).copy(alpha = 0.5f), Offset(cx - g.side * 0.075f, cy - g.side * 0.075f), Size(g.side * 0.15f, g.side * 0.15f), CornerRadius(g.side * 0.03f, g.side * 0.03f), style = Stroke(g.side * 0.006f))
                val face = if (awaitingRoll) "?" else "$dice"
                text.draw(drawContext.canvas.nativeCanvas, face, cx, cy, g.side * 0.085f, android.graphics.Color.argb(235, 60, 45, 30))
            }
            text.draw(drawContext.canvas.nativeCanvas, "飞行棋", cx, cy + g.side * 0.13f, g.side * 0.038f, android.graphics.Color.argb(130, 110, 80, 50), serifFont = true)
        }
    }
}

private fun planeOffset(g: AeroGeom, planes: IntArray, sideIdx: Int, k: Int): Offset {
    val p = planes[sideIdx * 4 + k]
    return when {
        p < 0 -> {
            // 机场：4 个位置排成一行
            if (sideIdx == 0) Offset(g.ox + g.side * 0.13f + k * g.side * 0.047f, g.oy + g.side * 0.86f)
            else Offset(g.ox + g.side * 0.87f - k * g.side * 0.047f, g.oy + g.side * 0.14f)
        }
        p < Aero.RING -> {
            val c = g.cellCenter(Aero.cell(sideIdx, p))
            // 同格多架时错开一点
            val same = (0 until 4).count { j -> j < k && planes[sideIdx * 4 + j] in 0 until Aero.RING && Aero.cell(sideIdx, planes[sideIdx * 4 + j]) == Aero.cell(sideIdx, p) }
            c + Offset((same % 2) * g.step * 0.16f, (same / 2) * g.step * 0.16f)
        }
        p < Aero.FINISH -> g.homeCenter(sideIdx, p - Aero.RING)
        else -> {
            val end = g.homeCenter(sideIdx, 5)
            if (sideIdx == 0) end + Offset(g.side * 0.075f, 0f) else end - Offset(g.side * 0.075f, 0f)
        }
    }
}

@Composable
fun AeroScreen(level: Int, onBack: () -> Unit) {
    val c = remember(level) { AeroController(level) }
    BackHandler { onBack() }

    LaunchedEffect(c.aiTick) {
        if (c.aiTick == 0) return@LaunchedEffect
        c.aiTurn()
    }

    val res = c.result
    val home0 = (0 until 4).count { c.planes[it] == Aero.FINISH }
    val home1 = (4 until 8).count { c.planes[it] == Aero.FINISH }
    val dock0 = (0 until 4).count { c.planes[it] < 0 }
    val dock1 = (4 until 8).count { c.planes[it] < 0 }

    GameFrame(
        title = "飞行棋",
        subtitle = "难度 ${levelLabel(level)} · 你执红（左下起飞）· 掷 6 可起飞",
        accent = AERO_ACCENT,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFFF3E6), Color(0xFFFFE6CF), Color(0xFFF5D3BA))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> { dotColor = AERO_ACCENT; statusText = "对局结束 · ${if (res == 0) "你获胜" else "电脑获胜"}" }
                c.thinking -> { dotColor = Color(0xFF1E88E5); statusText = "电脑掷骰、起飞中…" }
                c.turn == 0 && c.awaitingRoll -> { dotColor = Color(0xFFD84343); statusText = "你的回合 · 点下方「🎲 掷骰子」" }
                c.turn == 0 && c.legal.isNotEmpty() -> { dotColor = Color(0xFFD84343); statusText = "掷出 ${c.dice} 点，请点一架飞机（共 ${c.legal.size} 架可走）" }
                c.turn == 0 && c.dice == 6 -> { dotColor = Color(0xFFD84343); statusText = "掷出 6，再掷一次 · 点「🎲 掷骰子」" }
                else -> { dotColor = Color(0xFFD84343); statusText = "你的回合" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            AeroBoardView(
                planes = c.planes, legal = c.legal, dice = c.dice, awaitingRoll = c.awaitingRoll,
                enabled = !c.thinking && res == null && c.turn == 0 && c.legal.isNotEmpty(),
                onTapPlane = { c.tapPlane(it) }, modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount + 1} 回合", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "每人 4 架飞机。掷出 6 点可以让一架飞机从「机场」起飞到标记「起」的格子；掷出 6 点后还能再掷一次（连续三个 6 则本轮作废）。飞机沿彩色跑道前进，落在自己颜色的格子上可再向前跳 4 格；落在对方飞机所在格，对方回机场重新起飞。跑完一圈后进入自己的终点跑道，必须刚好走到终点才算到家，4 架先到家者获胜。",
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("你：到家 $home0/4 · 机场 $dock0　　电脑：到家 $home1/4 · 机场 $dock1", fontSize = 12.sp, color = Palette.InkSoft, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(AERO_ACCENT.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(
                when (level) {
                    1 -> "入门：电脑随手选一架飞机走。"
                    2 -> "初级：会优先起飞和前进。"
                    3 -> "中级：懂得追击、吃掉你的飞机。"
                    4 -> "高级：会算计位置，避开危险格。"
                    else -> "大师：步步为营，几乎不给你可乘之机。"
                },
                fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text("提示：点下方「🎲 掷骰子」掷出点数，再用金色光环标出的飞机走棋。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionButton(
                    text = "🎲 掷骰子", accent = AERO_ACCENT, onClick = { c.rollForPlayer() },
                    enabled = res == null && !c.thinking && c.turn == 0 && c.awaitingRoll,
                    modifier = Modifier.weight(1.3f), filled = true,
                )
                SmallActionButton(
                    text = "认输", accent = AERO_ACCENT, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = "重开", accent = AERO_ACCENT, onClick = { c.reset() },
                    modifier = Modifier.weight(0.9f),
                )
            }
        },
        overlay = {
            if (res != null) {
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = if (res == 0) "你赢了！" else "电脑获胜",
                        message = if (res == 0) "4 架飞机全部到家，厉害！" else "电脑先到家了，再来一局吧。",
                        accent = AERO_ACCENT, onRestart = { c.reset() }, onHome = onBack,
                    )
                }
            }
        },
    )
}