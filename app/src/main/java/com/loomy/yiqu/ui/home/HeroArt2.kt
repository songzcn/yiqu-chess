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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import com.loomy.yiqu.game.checkers.CheckerBoard
import com.loomy.yiqu.game.dsq.DsqRules
import com.loomy.yiqu.ui.common.NativeText

private val CHESS_WHITE_GLYPH = "\u265A\u265B\u265C\u265D\u265E\u265F" // ♚♛♜♝♞♟

/** 首页：国际象棋插画 */
@Composable
fun ChessHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFE9E3D3), Color(0xFFD8D0B8), Color(0xFFC6BC9F))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val cell = minOf(w / 8.8f, h / 5.9f)
        val ox = (w - 8 * cell) / 2f - w * 0.10f
        val oy = (h - 5 * cell) / 2f
        for (r in 0..4) for (c in 0..7) {
            val light = (r + c) % 2 == 0
            drawRect(
                if (light) Color(0xFFF0DDBB) else Color(0xFFB08A62),
                Offset(ox + c * cell, oy + r * cell), Size(cell, cell),
            )
        }
        drawRect(Color(0xFF6B4A2B).copy(alpha = 0.6f), Offset(ox, oy), Size(8 * cell, 5 * cell), style = Stroke(cell * 0.06f))
        // 棋子：用实心国际象棋字形（黑色字形 + 白/黑填色）
        data class Cp(val r: Int, val c: Int, val k: Int, val white: Boolean)
        val pieces = listOf(
            Cp(0, 3, 0, false), Cp(0, 4, 1, false), Cp(0, 7, 2, false), Cp(1, 5, 4, false), Cp(2, 2, 5, false), Cp(2, 6, 5, false),
            Cp(4, 3, 0, true), Cp(4, 0, 2, true), Cp(4, 6, 3, true), Cp(3, 4, 4, true), Cp(2, 1, 5, true),
        )
        for (p in pieces) {
            val cx = ox + p.c * cell + cell / 2f
            val cy = oy + p.r * cell + cell / 2f
            val glyph = CHESS_WHITE_GLYPH[p.k].toString()
            if (p.white) {
                text.drawOutlined(
                    drawContext.canvas.nativeCanvas, glyph, cx, cy + cell * 0.03f, cell * 0.90f,
                    android.graphics.Color.argb(255, 255, 250, 240),
                    android.graphics.Color.argb(255, 43, 37, 32),
                    cell * 0.05f, symbolsFont = true,
                )
            } else {
                text.drawOutlined(
                    drawContext.canvas.nativeCanvas, glyph, cx, cy + cell * 0.03f, cell * 0.90f,
                    android.graphics.Color.argb(255, 45, 38, 32),
                    android.graphics.Color.argb(255, 20, 16, 13),
                    cell * 0.035f, symbolsFont = true,
                )
            }
        }
        // 右下角装饰字
        text.draw(drawContext.canvas.nativeCanvas, "♞", w * 0.89f, h * 0.70f, w * 0.19f, android.graphics.Color.argb(34, 60, 50, 40), symbolsFont = true, bold = false)
    }
}

/** 首页：日本将棋插画 */
@Composable
fun ShogiHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFEFD9AC), Color(0xFFE2C388), Color(0xFFD3AE6C))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val cell = minOf(w / 9.6f, h / 5.9f)
        val ox = (w - 8 * cell) / 2f - w * 0.06f
        val oy = (h - 4 * cell) / 2f
        val line = Color(0xFF4A3418).copy(alpha = 0.65f)
        for (i in 0..8) drawLine(line, Offset(ox + i * cell, oy), Offset(ox + i * cell, oy + 4 * cell), cell * 0.04f)
        for (i in 0..4) drawLine(line, Offset(ox, oy + i * cell), Offset(ox + 8 * cell, oy + i * cell), cell * 0.04f)
        // 星位
        for (r in intArrayOf(1, 3)) for (c in intArrayOf(2, 6)) drawCircle(line, cell * 0.08f, Offset(ox + c * cell, oy + r * cell))

        fun piece(r: Int, c: Int, kanji: String, top: Boolean, red: Boolean) {
            val cx = ox + c * cell
            val cy = oy + r * cell + cell / 2f
            val half = cell * 0.42f
            fun path(px: Float, py: Float): Path {
                val p = Path()
                p.moveTo(px, py - half * 0.95f)
                p.lineTo(px + half * 0.78f, py - half * 0.45f)
                p.lineTo(px + half * 0.95f, py + half * 0.78f)
                p.lineTo(px - half * 0.95f, py + half * 0.78f)
                p.lineTo(px - half * 0.78f, py - half * 0.45f)
                p.close()
                return p
            }
            drawPath(path(cx, cy + cell * 0.03f), Color(0x33000000))
            rotate(if (top) 180f else 0f, Offset(cx, cy)) {
                drawPath(path(cx, cy), Brush.linearGradient(listOf(Color(0xFFFFF5E0), Color(0xFFEFD7A8)), Offset(cx, cy - half), Offset(cx, cy + half)))
                drawPath(path(cx, cy), if (top) Color(0xFF7A3324) else Color(0xFF5B4023), style = Stroke(cell * 0.045f))
            }
            val canvas = drawContext.canvas.nativeCanvas
            canvas.save()
            if (top) canvas.rotate(180f, cx, cy)
            val col = if (red) android.graphics.Color.argb(255, 140, 46, 30) else android.graphics.Color.argb(255, 43, 33, 24)
            text.draw(canvas, kanji, cx, cy + cell * 0.05f, cell * 0.50f, col)
            canvas.restore()
        }
        piece(0, 4, "玉", true, true); piece(0, 3, "金", true, true); piece(0, 5, "金", true, true); piece(0, 1, "飛", true, true)
        piece(3, 4, "王", false, false); piece(3, 3, "金", false, false); piece(3, 5, "銀", false, false); piece(3, 0, "香", false, false); piece(3, 7, "桂", false, false); piece(2, 6, "角", false, false)
        // 右侧装饰
        text.draw(drawContext.canvas.nativeCanvas, "将", w * 0.90f, h * 0.36f, w * 0.13f, android.graphics.Color.argb(40, 255, 245, 224))
        text.draw(drawContext.canvas.nativeCanvas, "棋", w * 0.90f, h * 0.36f + w * 0.13f, w * 0.13f, android.graphics.Color.argb(40, 255, 245, 224))
    }
}

/** 首页：斗兽棋插画 */
@Composable
fun DsqHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFF0E4C4), Color(0xFFE3D3A6), Color(0xFFD5C08C))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val cell = minOf(w / 8.6f, h / 5.5f)
        val ox = (w - 6 * cell) / 2f - w * 0.12f
        val oy = (h - 4 * cell) / 2f
        // 取棋盘中间 7 列 × 5 行（行 2..6）作为插画区域
        for (r in 0..4) for (c in 0..6) {
            val br = r + 2
            val x0 = ox + c * cell
            val y0 = oy + r * cell
            val water = DsqRules.WATER[br * 7 + c]
            drawRect(
                if (water) Color(0xFF9CC3DE).copy(alpha = 0.9f) else Color(0xFFFFF8E8).copy(alpha = 0.35f),
                Offset(x0 + cell * 0.04f, y0 + cell * 0.04f), Size(cell * 0.92f, cell * 0.92f),
            )
        }
        val line = Color(0xFF7A6338).copy(alpha = 0.4f)
        for (i in 0..5) drawLine(line, Offset(ox, oy + i * cell), Offset(ox + 6 * cell, oy + i * cell), cell * 0.03f)
        for (i in 0..6) drawLine(line, Offset(ox + i * cell, oy), Offset(ox + i * cell, oy + 4 * cell), cell * 0.03f)

        data class Dp(val br: Int, val c: Int, val name: String, val red: Boolean)
        val list = listOf(
            Dp(2, 0, "鼠", false), Dp(2, 2, "豹", false), Dp(2, 4, "狼", false), Dp(2, 6, "象", false),
            Dp(6, 0, "象", true), Dp(6, 2, "狼", true), Dp(6, 4, "豹", true), Dp(6, 6, "鼠", true),
            Dp(4, 1, "鼠", true),
        )
        for (p in list) {
            val cx = ox + p.c * cell + cell / 2f
            val cy = oy + (p.br - 2) * cell + cell / 2f
            val col = if (p.red) Color(0xFFB3392E) else Color(0xFF2F5C8A)
            val rad = cell * 0.40f
            drawCircle(Color(0x33000000), rad, Offset(cx + cell * 0.02f, cy + cell * 0.04f))
            drawCircle(if (p.red) Color(0xFFFFF8EA) else Color(0xFFF5F9FD), rad, Offset(cx, cy))
            drawCircle(col, rad, Offset(cx, cy), style = Stroke(cell * 0.05f))
            text.draw(drawContext.canvas.nativeCanvas, p.name, cx, cy, cell * 0.50f, android.graphics.Color.argb(255, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()))
        }
        // 右侧“斗兽棋”装饰
        text.draw(drawContext.canvas.nativeCanvas, "斗", w * 0.90f, h * 0.30f, w * 0.075f, android.graphics.Color.argb(60, 120, 90, 40))
        text.draw(drawContext.canvas.nativeCanvas, "兽", w * 0.90f, h * 0.46f, w * 0.075f, android.graphics.Color.argb(60, 120, 90, 40))
        text.draw(drawContext.canvas.nativeCanvas, "棋", w * 0.90f, h * 0.62f, w * 0.075f, android.graphics.Color.argb(60, 120, 90, 40))
    }
}

/** 首页：跳棋插画（六角星棋盘 + 两方棋子） */
@Composable
fun CheckersHero(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFF3ECDA), Color(0xFFE8DDC0), Color(0xFFDBCCA4))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val px = CheckerArtProxy.PX
        val py = CheckerArtProxy.PY
        val scale = minOf(w * 0.50f / (CheckerArtProxy.XMAX - CheckerArtProxy.XMIN), h * 0.94f / (CheckerArtProxy.YMAX - CheckerArtProxy.YMIN))
        val cx0 = w * 0.36f
        val oy0 = h / 2f
        fun sx(i: Int) = cx0 + px[i] * scale
        fun sy(i: Int) = oy0 + py[i] * scale
        // 孔位
        for (i in 0 until CheckerBoard.N) {
            drawCircle(Color(0xFFFFF9EC).copy(alpha = 0.8f), scale * 0.40f, Offset(sx(i), sy(i)))
            drawCircle(Color(0xFF7A6338).copy(alpha = 0.35f), scale * 0.40f, Offset(sx(i), sy(i)), style = Stroke(scale * 0.06f))
        }
        // 两方初始棋子
        for (p in CheckerBoard.tipBottom) {
            val c = Offset(sx(p), sy(p)); val r = scale * 0.36f
            drawCircle(Color(0xFFC0392B), r, c)
            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.45f), r * 0.30f, Offset(c.x - r * 0.3f, c.y - r * 0.35f))
        }
        for (p in CheckerBoard.tipTop) {
            val c = Offset(sx(p), sy(p)); val r = scale * 0.36f
            drawCircle(Color(0xFF2F5C8A), r, c)
            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.45f), r * 0.30f, Offset(c.x - r * 0.3f, c.y - r * 0.35f))
        }
    }
}

private object CheckerArtProxy {
    val PX = FloatArray(CheckerBoard.N) { CheckerBoard.xs[it] + 0.5f * CheckerBoard.ys[it] }
    val PY = FloatArray(CheckerBoard.N) { CheckerBoard.ys[it] * 0.8660254f }
    val XMIN = PX.minOrNull() ?: 0f
    val XMAX = PX.maxOrNull() ?: 0f
    val YMIN = PY.minOrNull() ?: 0f
    val YMAX = PY.maxOrNull() ?: 0f
}

/** 首页：海战棋插画 */
@Composable
fun BattleshipHero(modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFDCEAF4), Color(0xFFBFD6E6), Color(0xFFA9C4D8))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val n = 10
        val cell = minOf(w * 0.56f / n, h * 0.86f / 6f)
        val ox = w * 0.08f
        val oy = (h - 5 * cell) / 2f
        // 展示 10 列 × 5 行
        for (r in 0..4) for (c in 0..n - 1) {
            drawRect(Color(0x22FFFFFF), Offset(ox + c * cell, oy + r * cell), Size(cell, cell))
            drawRect(Color(0xFF4A6A80).copy(alpha = 0.35f), Offset(ox + c * cell, oy + r * cell), Size(cell, cell), style = Stroke(cell * 0.04f))
        }
        // 舰船
        fun ship(r: Int, c0: Int, len: Int, sunk: Boolean) {
            for (k in 0 until len) {
                drawRoundRect(
                    if (sunk) Color(0xFFB03A2E).copy(alpha = 0.85f) else Color(0xFF5F7C93).copy(alpha = 0.92f),
                    Offset(ox + (c0 + k) * cell + cell * 0.08f, oy + r * cell + cell * 0.08f),
                    Size(cell * 0.84f, cell * 0.84f),
                    CornerRadius(cell * 0.2f, cell * 0.2f),
                )
            }
        }
        ship(1, 1, 4, false)
        ship(3, 5, 3, false)
        ship(4, 0, 1, true)
        // 命中 / 未中
        for ((r, c, hit) in listOf(Triple(1, 2, true), Triple(1, 3, false), Triple(3, 5, true), Triple(3, 6, false), Triple(0, 7, false), Triple(2, 8, true), Triple(4, 8, false), Triple(4, 3, true))) {
            val cx = ox + c * cell + cell / 2f
            val cy = oy + r * cell + cell / 2f
            if (hit) {
                drawCircle(Color(0xFFE07B2E), cell * 0.24f, Offset(cx, cy))
                drawCircle(Color(0xFF8E3B12), cell * 0.24f, Offset(cx, cy), style = Stroke(cell * 0.05f))
            } else {
                drawCircle(Color(0xFF3A5A70).copy(alpha = 0.6f), cell * 0.10f, Offset(cx, cy))
            }
        }
        // 右侧装饰：坐标 + 锚形符号
        text.draw(drawContext.canvas.nativeCanvas, "海战", w * 0.85f, h * 0.42f, w * 0.075f, android.graphics.Color.argb(120, 255, 255, 255))
        text.draw(drawContext.canvas.nativeCanvas, "⚓", w * 0.84f, h * 0.72f, w * 0.14f, android.graphics.Color.argb(110, 255, 255, 255), symbolsFont = true, bold = false)
    }
}

/** 首页：五子棋插画 */
@Composable
fun GomokuHero(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFEFD8AE), Color(0xFFE3C58F), Color(0xFFD6B478))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val cell = minOf(w / 11.5f, h / 7.4f)
        val cols = 9
        val rows = 6
        val ox = (w - (cols - 1) * cell) / 2f - w * 0.06f
        val oy = (h - (rows - 1) * cell) / 2f
        val line = Color(0xFF4A3418).copy(alpha = 0.7f)
        for (i in 0 until cols) drawLine(line, Offset(ox + i * cell, oy), Offset(ox + i * cell, oy + (rows - 1) * cell), cell * 0.04f)
        for (i in 0 until rows) drawLine(line, Offset(ox, oy + i * cell), Offset(ox + (cols - 1) * cell, oy + i * cell), cell * 0.04f)
        // 棋子：黑棋五连
        data class St(val r: Int, val c: Int, val black: Boolean)
        val stones = listOf(
            St(0, 2, false), St(0, 5, false), St(1, 3, false), St(1, 6, true),
            St(2, 2, true), St(2, 3, true), St(2, 4, true), St(2, 5, true), St(3, 1, false),
            St(3, 2, true), St(4, 3, false), St(4, 4, true), St(5, 7, false),
        )
        val r = cell * 0.46f
        for (s in stones) {
            val cx = ox + s.c * cell
            val cy = oy + s.r * cell
            drawCircle(Color(0x33000000), r, Offset(cx + cell * 0.04f, cy + cell * 0.06f))
            if (s.black) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF6C6C6C), Color(0xFF2A2A2A), Color(0xFF0C0C0C)), Offset(cx - r * 0.35f, cy - r * 0.4f), r * 1.9f), r, Offset(cx, cy))
            } else {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF5F2E8), Color(0xFFCFC8B5)), Offset(cx - r * 0.35f, cy - r * 0.4f), r * 1.9f), r, Offset(cx, cy))
                drawCircle(Color(0xFF8E8775).copy(alpha = 0.7f), r, Offset(cx, cy), style = Stroke(cell * 0.04f))
            }
        }
        // 五连金圈
        for (c in 2..5) drawCircle(Color(0xFFE8B43F), cell * 0.52f, Offset(ox + 2 * cell + (c - 2) * cell, oy + 2 * cell), style = Stroke(cell * 0.07f))
        // 右侧装饰
        val text = NativeText()
        text.draw(drawContext.canvas.nativeCanvas, "五", w * 0.88f, h * 0.36f, w * 0.10f, android.graphics.Color.argb(60, 93, 64, 39))
        text.draw(drawContext.canvas.nativeCanvas, "子", w * 0.88f, h * 0.36f + w * 0.10f, w * 0.10f, android.graphics.Color.argb(60, 93, 64, 39))
    }
}

/** 首页：井字棋插画 */
@Composable
fun TttHero(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(0xFFF6EFE2), Color(0xFFEDE0CC), Color(0xFFE1D0B5))),
            size = size, cornerRadius = CornerRadius(0f, 0f),
        )
        val cell = minOf(h * 0.92f / 3.2f, w * 0.4f / 3.2f)
        val ox = w * 0.14f
        val oy = (h - 3 * cell) / 2f
        // 底板
        drawRoundRect(Color(0xFFFFFBF0).copy(alpha = 0.85f), Offset(ox - cell * 0.1f, oy - cell * 0.1f), Size(3.2f * cell, 3.2f * cell), CornerRadius(cell * 0.2f, cell * 0.2f))
        val line = Color(0xFF5A4A2E).copy(alpha = 0.75f)
        for (i in 1..2) {
            drawLine(line, Offset(ox + i * cell, oy + cell * 0.08f), Offset(ox + i * cell, oy + 2.92f * cell), cell * 0.07f, cap = StrokeCap.Round)
            drawLine(line, Offset(ox + cell * 0.08f, oy + i * cell), Offset(ox + 2.92f * cell, oy + i * cell), cell * 0.07f, cap = StrokeCap.Round)
        }
        fun cx(i: Int) = ox + (i % 3 + 0.5f) * cell
        fun cy(i: Int) = oy + (i / 3 + 0.5f) * cell
        // 金色连线（X 对角线）
        drawLine(Color(0xFFE8B43F).copy(alpha = 0.9f), Offset(cx(0), cy(0)), Offset(cx(8), cy(8)), cell * 0.14f, cap = StrokeCap.Round)
        // X: 0,4,8 ; O: 2,5
        for (i in intArrayOf(0, 4, 8)) {
            val d = cell * 0.26f
            drawLine(Color(0xFFB3392E), Offset(cx(i) - d, cy(i) - d), Offset(cx(i) + d, cy(i) + d), cell * 0.12f, cap = StrokeCap.Round)
            drawLine(Color(0xFFB3392E), Offset(cx(i) + d, cy(i) - d), Offset(cx(i) - d, cy(i) + d), cell * 0.12f, cap = StrokeCap.Round)
        }
        for (i in intArrayOf(2, 5)) {
            drawCircle(Color(0xFF2F5C8A), cell * 0.30f, Offset(cx(i), cy(i)), style = Stroke(cell * 0.12f))
        }
        // 右侧大字装饰
        val text = NativeText()
        text.draw(drawContext.canvas.nativeCanvas, "XO", w * 0.72f, h * 0.50f, w * 0.20f, android.graphics.Color.argb(38, 107, 74, 138), symbolsFont = false, bold = true)
    }
}