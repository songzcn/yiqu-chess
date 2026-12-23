package com.loomy.yiqu.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import com.loomy.yiqu.ui.common.NativeText

private fun DrawScope.drawToken(
    text: NativeText,
    cx: Float,
    cy: Float,
    radius: Float,
    glyph: String,
    ink: Color,
    cell: Float,
    selected: Boolean = false,
    fillLight: Color = Color(0xFFFFF8E8),
    fillDark: Color = Color(0xFFECDCBC),
    rotation: Float = 0f,
) {
    rotate(rotation, Offset(cx, cy)) {
        if (selected) {
            drawCircle(Color(0xFFD9952B).copy(alpha = 0.9f), radius + cell * 0.09f, Offset(cx, cy), style = Stroke(cell * 0.07f))
        }
        drawCircle(Color(0x33000000), radius, Offset(cx + cell * 0.03f, cy + cell * 0.06f))
        drawCircle(
            Brush.radialGradient(listOf(fillLight, fillDark), Offset(cx - radius * 0.3f, cy - radius * 0.35f), radius * 1.8f),
            radius,
            Offset(cx, cy),
        )
        drawCircle(ink.copy(alpha = 0.9f), radius, Offset(cx, cy), style = Stroke(cell * 0.055f))
        drawCircle(ink.copy(alpha = 0.4f), radius * 0.80f, Offset(cx, cy), style = Stroke(cell * 0.028f))
        text.draw(
            drawContext.canvas.nativeCanvas, glyph, cx, cy, cell * 0.62f,
            android.graphics.Color.argb(255, (ink.red * 255).toInt(), (ink.green * 255).toInt(), (ink.blue * 255).toInt()),
        )
    }
}

private fun DrawScope.drawGoStone(cx: Float, cy: Float, radius: Float, black: Boolean) {
    drawCircle(Color(0x40000000), radius, Offset(cx + radius * 0.10f, cy + radius * 0.16f))
    if (black) {
        drawCircle(
            Brush.radialGradient(
                colors = listOf(Color(0xFF6E6E6E), Color(0xFF262626), Color(0xFF0C0C0C)),
                center = Offset(cx - radius * 0.35f, cy - radius * 0.4f),
                radius = radius * 1.8f,
            ),
            radius, Offset(cx, cy),
        )
        drawCircle(Color(0xFF050505), radius, Offset(cx, cy), style = Stroke(radius * 0.05f))
    } else {
        drawCircle(
            Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFF4F1E8), Color(0xFFCFC9B8)),
                center = Offset(cx - radius * 0.35f, cy - radius * 0.4f),
                radius = radius * 1.8f,
            ),
            radius, Offset(cx, cy),
        )
        drawCircle(Color(0xFF9E9786).copy(alpha = 0.7f), radius, Offset(cx, cy), style = Stroke(radius * 0.07f))
    }
}

/** 首页：中国象棋插画 */
@Composable
fun XiangqiHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFF1DDB7), Color(0xFFE4C590), Color(0xFFD9B478))),
            size = size,
            cornerRadius = CornerRadius(0f, 0f),
        )
        // 淡淡的远山
        drawCircle(Color(0xFFB98F55).copy(alpha = 0.14f), w * 0.42f, Offset(w * 0.82f, h * 0.18f))
        drawCircle(Color(0xFFB98F55).copy(alpha = 0.10f), w * 0.30f, Offset(w * 0.66f, h * 0.34f))

        val cell = minOf(w / 9.6f, h / 6.7f)
        val ox = (w - 8 * cell) / 2f
        val oy = (h - 5 * cell) / 2f
        val line = Color(0xFF6B4A2B).copy(alpha = 0.55f)
        val lw = cell * 0.035f
        for (r in 0..5) drawLine(line, Offset(ox, oy + r * cell), Offset(ox + 8 * cell, oy + r * cell), lw)
        for (c in 0..8) {
            if (c == 0 || c == 8 || c == 4) {
                drawLine(line, Offset(ox + c * cell, oy), Offset(ox + c * cell, oy + 5 * cell), lw)
            } else {
                drawLine(line, Offset(ox + c * cell, oy), Offset(ox + c * cell, oy + 2 * cell), lw)
                drawLine(line, Offset(ox + c * cell, oy + 3 * cell), Offset(ox + c * cell, oy + 5 * cell), lw)
            }
        }
        // 楚河汉界
        val river = android.graphics.Color.argb(120, 107, 74, 43)
        text.paint.letterSpacing = 0.4f
        text.draw(drawContext.canvas.nativeCanvas, "楚河", (ox + 1.5f * cell), oy + 2.5f * cell, cell * 0.62f, river)
        text.draw(drawContext.canvas.nativeCanvas, "汉界", (ox + 6.5f * cell), oy + 2.5f * cell, cell * 0.62f, river)
        text.paint.letterSpacing = 0f

        val red = Color(0xFFB3261E)
        val black = Color(0xFF2A2622)
        data class P(val r: Int, val c: Int, val g: String, val red: Boolean, val sel: Boolean = false, val rot: Float = 0f)
        val pieces = listOf(
            P(0, 4, "将", false), P(0, 5, "士", false), P(2, 0, "车", false), P(1, 7, "马", false),
            P(5, 4, "帅", true, sel = true), P(5, 3, "仕", true), P(3, 8, "车", true), P(4, 1, "炮", true), P(4, 6, "兵", true),
            P(1, 2, "象", false, rot = -6f),
        )
        for (p in pieces) {
            val cx = ox + p.c * cell
            val cy = oy + p.r * cell
            if (p.g.isEmpty()) continue
            drawToken(
                text, cx, cy, cell * 0.44f, p.g, if (p.red) red else black, cell,
                selected = p.sel, rotation = p.rot,
            )
        }
        // 右下角一枚“弈”字印章（半出血在卡片边缘外）
        val sealX = w * 0.935f
        val sealY = h * 0.88f
        drawCircle(Color(0x1FB8452F), w * 0.13f, Offset(sealX, sealY))
        drawCircle(Color(0x33B8452F), w * 0.13f, Offset(sealX, sealY), style = Stroke(w * 0.006f))
        text.draw(drawContext.canvas.nativeCanvas, "弈", sealX, sealY, w * 0.13f, android.graphics.Color.argb(110, 184, 69, 47))
    }
}

/** 首页：围棋插画 */
@Composable
fun GoHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFE2C18E), Color(0xFFCFA66C), Color(0xFFBB8F58))),
            size = size,
            cornerRadius = CornerRadius(0f, 0f),
        )
        // 木纹
        for (i in 0 until 7) {
            val y = h * (i + 0.5f) / 7f
            drawLine(Color(0xFF9C7445).copy(alpha = 0.10f), Offset(0f, y), Offset(w, y + h * 0.02f), h * 0.018f, cap = StrokeCap.Round)
        }
        val n = 7
        val cell = minOf(w / 10.6f, h / 8.2f) * 1.12f
        val gx = w * 0.14f
        val gy = (h - (n - 1) * cell) / 2f
        val line = Color(0xFF4A3620).copy(alpha = 0.75f)
        val lw = cell * 0.045f
        for (i in 0 until n) {
            drawLine(line, Offset(gx, gy + i * cell), Offset(gx + (n - 1) * cell, gy + i * cell), lw)
            drawLine(line, Offset(gx + i * cell, gy), Offset(gx + i * cell, gy + (n - 1) * cell), lw)
        }
        // 星位
        for (i in intArrayOf(1, 3, 5)) for (j in intArrayOf(1, 3, 5)) {
            if (i == 3 && j == 3) continue
            drawCircle(Color(0xFF4A3620).copy(alpha = 0.8f), cell * 0.09f, Offset(gx + i * cell, gy + j * cell))
        }
        // 棋子
        val stones: List<Triple<Int, Int, Boolean>> = listOf(
            Triple(1, 1, true), Triple(1, 2, false), Triple(2, 4, false), Triple(2, 5, true),
            Triple(4, 2, true), Triple(4, 4, false), Triple(5, 1, false), Triple(5, 3, true), Triple(5, 5, false),
            Triple(3, 3, true), Triple(1, 4, false), Triple(4, 1, true), Triple(3, 5, true),
        )
        for ((x, y, black) in stones) {
            drawGoStone(gx + x * cell, gy + y * cell, cell * 0.46f, black)
        }
        // 最后一手标记
        drawCircle(Color(0xFFB8452F), cell * 0.10f, Offset(gx + 4 * cell, gy + 4 * cell))
        // 竖排“围棋”印章字
        text.draw(drawContext.canvas.nativeCanvas, "围", w * 0.90f, h * 0.34f, w * 0.075f, android.graphics.Color.argb(140, 255, 248, 232))
        text.draw(drawContext.canvas.nativeCanvas, "棋", w * 0.90f, h * 0.34f + w * 0.085f, w * 0.075f, android.graphics.Color.argb(140, 255, 248, 232))
    }
}

/** 首页：军棋插画（半盘 + 明暗棋子） */
@Composable
fun JunqiHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFF6B7350), Color(0xFF565E3F), Color(0xFF454B33))),
            size = size,
            cornerRadius = CornerRadius(0f, 0f),
        )
        // 背景五角星水印
        text.draw(drawContext.canvas.nativeCanvas, "★", w * 0.91f, h * 0.20f, w * 0.22f, android.graphics.Color.argb(26, 255, 255, 255))
        // 右侧装饰字
        text.draw(drawContext.canvas.nativeCanvas, "军", w * 0.76f, h * 0.40f, w * 0.15f, android.graphics.Color.argb(46, 255, 250, 232))
        text.paint.letterSpacing = 0.35f
        text.draw(drawContext.canvas.nativeCanvas, "夺旗为胜", w * 0.735f, h * 0.76f, w * 0.042f, android.graphics.Color.argb(150, 240, 232, 206), bold = true, serifFont = false)
        text.paint.letterSpacing = 0f

        val cols = 5; val rows = 6
        val cell = minOf(w / 6.8f, h / 6.6f)
        val ox = (w - (cols - 1) * cell) / 2f - w * 0.185f
        val oy = (h - (rows - 1) * cell) / 2f
        val road = Color(0xFFE4D9BC).copy(alpha = 0.55f)
        val rail = Color(0xFFF3E8C8).copy(alpha = 0.85f)

        fun pt(r: Int, c: Int) = Offset(ox + c * cell, oy + r * cell)
        fun isCamp(r: Int, c: Int) = (r == 1 && (c == 1 || c == 3)) || (r == 2 && c == 2) || (r == 3 && (c == 1 || c == 3))
        fun isHq(r: Int, c: Int) = r == 5 && (c == 1 || c == 3)
        fun isRailH(r: Int) = r == 0 || r == 4
        fun isRailV(c: Int) = c == 0 || c == 4

        // 公路：横竖相邻
        for (r in 0 until rows) for (c in 0 until cols) {
            if (c < cols - 1) drawLine(road, pt(r, c), pt(r, c + 1), cell * 0.035f)
            if (r < rows - 1) drawLine(road, pt(r, c), pt(r + 1, c), cell * 0.035f)
        }
        // 行营斜线
        for (r in 0 until rows) for (c in 0 until cols) {
            if (isCamp(r, c)) {
                for (dr in -1..1 step 2) for (dc in -1..1 step 2) {
                    val nr = r + dr; val nc = c + dc
                    if (nr in 0 until rows && nc in 0 until cols) {
                        if (!isCamp(nr, nc)) drawLine(road, pt(r, c), pt(nr, nc), cell * 0.035f)
                    }
                }
            }
        }
        // 铁路（粗线 + 亮点）
        fun railLine(a: Offset, b: Offset) {
            drawLine(rail, a, b, cell * 0.11f, cap = StrokeCap.Round)
            drawLine(Color(0xFF565E3F), a, b, cell * 0.045f, cap = StrokeCap.Round)
        }
        for (r in 0 until rows) if (isRailH(r)) railLine(pt(r, 0), pt(r, cols - 1))
        for (c in 0 until cols) if (isRailV(c)) railLine(pt(0, c), pt(4, c))

        // 行营圆圈 / 大本营方框
        for (r in 0 until rows) for (c in 0 until cols) {
            val p = pt(r, c)
            if (isCamp(r, c)) {
                drawCircle(Color(0xFFE9DFC2).copy(alpha = 0.20f), cell * 0.40f, p)
                drawCircle(Color(0xFFE4D9BC).copy(alpha = 0.75f), cell * 0.40f, p, style = Stroke(cell * 0.05f))
            } else if (isHq(r, c)) {
                val s = cell * 0.66f
                drawRoundRect(Color(0xFFE4D9BC).copy(alpha = 0.16f), Offset(p.x - s / 2, p.y - s / 2), Size(s, s), CornerRadius(cell * 0.12f, cell * 0.12f))
                drawRoundRect(Color(0xFFE4D9BC).copy(alpha = 0.75f), Offset(p.x - s / 2, p.y - s / 2), Size(s, s), CornerRadius(cell * 0.12f, cell * 0.12f), style = Stroke(cell * 0.05f))
            } else {
                drawCircle(Color(0xFFE4D9BC).copy(alpha = 0.45f), cell * 0.055f, p)
            }
        }

        // 棋子（正面：米白底红字；背面：墨青底）
        data class Tok(val r: Int, val c: Int, val g: String, val red: Boolean, val hidden: Boolean = false)
        val tokens = listOf(
            Tok(5, 1, "旗", true), Tok(5, 3, "", false, hidden = true),
            Tok(4, 0, "司", true), Tok(4, 2, "军", true), Tok(4, 4, "炸", true, hidden = true),
            Tok(3, 1, "", false, hidden = true), Tok(3, 3, "师", true),
            Tok(2, 2, "雷", true, hidden = true), Tok(2, 0, "", false, hidden = true),
            Tok(1, 1, "", false, hidden = true), Tok(1, 3, "团", true),
            Tok(0, 2, "兵", true), Tok(0, 4, "营", false, hidden = true), Tok(0, 0, "旅", true),
        )
        for (t in tokens) {
            val p = pt(t.r, t.c)
            val size = cell * 0.78f
            val tl = Offset(p.x - size / 2, p.y - size / 2)
            val corner = CornerRadius(cell * 0.16f, cell * 0.16f)
            drawRoundRect(Color(0x40000000), tl + Offset(cell * 0.03f, cell * 0.06f), Size(size, size), corner)
            if (t.hidden) {
                drawRoundRect(
                    Brush.linearGradient(listOf(Color(0xFF3D4B57), Color(0xFF2B3540))),
                    tl, Size(size, size), corner,
                )
                drawRoundRect(Color(0xFF71879A).copy(alpha = 0.8f), tl, Size(size, size), corner, style = Stroke(cell * 0.035f))
                text.draw(drawContext.canvas.nativeCanvas, "★", p.x, p.y, cell * 0.40f, android.graphics.Color.argb(190, 173, 196, 214))
            } else {
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF9EC), Color(0xFFEBD9B4))), tl, Size(size, size), corner)
                drawRoundRect(Color(0xFFB3392E).copy(alpha = 0.85f), tl, Size(size, size), corner, style = Stroke(cell * 0.04f))
                text.draw(drawContext.canvas.nativeCanvas, t.g, p.x, p.y, cell * 0.46f, android.graphics.Color.argb(255, 179, 57, 46))
            }
        }
    }
}