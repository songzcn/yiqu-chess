package com.loomy.yiqu.ui.xiangqi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.loomy.yiqu.game.xiangqi.XiangqiRules
import com.loomy.yiqu.ui.common.NativeText

private val RED_COLOR = Color(0xFFB3261E)
private val BLACK_COLOR = Color(0xFF2A2622)
private val GOLD_ACCENT = Color(0xFFD9952B)

private val RED_GLYPHS = arrayOf("帅", "仕", "相", "马", "车", "炮", "兵")
private val BLACK_GLYPHS = arrayOf("将", "士", "象", "马", "车", "炮", "卒")

/** 棋盘几何信息：把 (行, 列) 换算为像素坐标；flip = true 时上下旋转 180°（联机时后手方视角）。 */
class XiangqiGeometry(val w: Float, val h: Float, val flip: Boolean = false) {
    val cell: Float = minOf(w / 9.05f, h / 10.05f)
    val ox: Float = (w - 8f * cell) / 2f
    val oy: Float = (h - 9f * cell) / 2f

    fun px(c: Int): Float = ox + c * cell
    fun py(r: Int): Float = oy + r * cell
    private fun vc(c: Int): Int = if (flip) 8 - c else c
    private fun vr(r: Int): Int = if (flip) 9 - r else r
    fun ix(idx: Int): Float = px(vc(idx % 9))
    fun iy(idx: Int): Float = py(vr(idx / 9))
    /** 屏幕上的 (行, 列) → 棋盘 idx。 */
    fun idxAt(r: Int, c: Int): Int = vr(r) * 9 + vc(c)
}

@Composable
fun XiangqiBoardView(
    board: IntArray,
    selected: Int,
    targets: IntArray,
    lastMove: Int,
    checkedKing: Int,
    enabled: Boolean,
    onTapCell: (Int) -> Unit,
    modifier: Modifier = Modifier,
    flip: Boolean = false,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, flip) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val g = XiangqiGeometry(size.width.toFloat(), size.height.toFloat(), flip)
                        val c = Math.round((pos.x - g.ox) / g.cell)
                        val r = Math.round((pos.y - g.oy) / g.cell)
                        if (r in 0..9 && c in 0..8) {
                            val dx = pos.x - g.px(c)
                            val dy = pos.y - g.py(r)
                            if (dx * dx + dy * dy <= (g.cell * 0.62f) * (g.cell * 0.62f)) {
                                onTapCell(g.idxAt(r, c))
                            }
                        }
                    }
                },
        ) {
            val g = XiangqiGeometry(size.width, size.height, flip)
            drawBoard(g, text)
            // 上一步落点
            if (lastMove != 0) {
                val from = XiangqiRules.fromOf(lastMove)
                val to = XiangqiRules.toOf(lastMove)
                for (idx in intArrayOf(from, to)) {
                    drawCircle(
                        color = GOLD_ACCENT.copy(alpha = 0.85f),
                        radius = g.cell * 0.47f,
                        center = Offset(g.ix(idx), g.iy(idx)),
                        style = Stroke(width = g.cell * 0.05f),
                    )
                }
            }
            // 被将军的将/帅
            if (checkedKing >= 0) {
                drawCircle(
                    color = Color(0xFFE03B2F),
                    radius = g.cell * 0.50f,
                    center = Offset(g.ix(checkedKing), g.iy(checkedKing)),
                    style = Stroke(width = g.cell * 0.07f),
                )
            }
            // 可走位置提示
            for (t in targets) {
                if (board[t] == 0) {
                    drawCircle(
                        color = Color(0xFF2F6F5E).copy(alpha = 0.72f),
                        radius = g.cell * 0.11f,
                        center = Offset(g.ix(t), g.iy(t)),
                    )
                } else {
                    drawCircle(
                        color = Color(0xFF2F6F5E).copy(alpha = 0.85f),
                        radius = g.cell * 0.47f,
                        center = Offset(g.ix(t), g.iy(t)),
                        style = Stroke(width = g.cell * 0.07f),
                    )
                }
            }
            // 棋子
            for (i in 0 until 90) {
                val code = board[i]
                if (code == 0) continue
                drawPiece(g, text, i, code, i == selected)
            }
        }
    }
}

private fun DrawScope.drawBoard(g: XiangqiGeometry, text: NativeText) {
    val pad = g.cell * 0.35f
    val corner = CornerRadius(g.cell * 0.32f, g.cell * 0.32f)
    val boardLeft = g.ox - pad
    val boardTop = g.oy - pad
    val boardW = 8f * g.cell + pad * 2f
    val boardH = 9f * g.cell + pad * 2f
    // 木质底板
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFF3E0BC), Color(0xFFE7CB98), Color(0xFFE0BF87))),
        topLeft = Offset(boardLeft, boardTop),
        size = Size(boardW, boardH),
        cornerRadius = corner,
    )
    drawRoundRect(
        color = Color(0xFF8A6238).copy(alpha = 0.55f),
        topLeft = Offset(boardLeft, boardTop),
        size = Size(boardW, boardH),
        cornerRadius = corner,
        style = Stroke(width = g.cell * 0.05f),
    )

    val line = Color(0xFF5D4027).copy(alpha = 0.85f)
    val lw = g.cell * 0.035f
    // 外框（双层）
    val b = g.cell * 0.12f
    drawRect(
        color = line,
        topLeft = Offset(g.ox - b, g.oy - b),
        size = Size(8f * g.cell + 2 * b, 9f * g.cell + 2 * b),
        style = Stroke(width = lw * 1.5f),
    )
    // 横线
    for (r in 0..9) {
        drawLine(line, Offset(g.px(0), g.py(r)), Offset(g.px(8), g.py(r)), lw)
    }
    // 竖线
    for (c in 0..8) {
        if (c == 0 || c == 8) {
            drawLine(line, Offset(g.px(c), g.py(0)), Offset(g.px(c), g.py(9)), lw)
        } else {
            drawLine(line, Offset(g.px(c), g.py(0)), Offset(g.px(c), g.py(4)), lw)
            drawLine(line, Offset(g.px(c), g.py(5)), Offset(g.px(c), g.py(9)), lw)
        }
    }
    // 九宫斜线
    drawLine(line, Offset(g.px(3), g.py(0)), Offset(g.px(5), g.py(2)), lw)
    drawLine(line, Offset(g.px(5), g.py(0)), Offset(g.px(3), g.py(2)), lw)
    drawLine(line, Offset(g.px(3), g.py(7)), Offset(g.px(5), g.py(9)), lw)
    drawLine(line, Offset(g.px(5), g.py(7)), Offset(g.px(3), g.py(9)), lw)

    // 兵/炮位的十字星点
    val marks = intArrayOf(
        3 * 9 + 0, 3 * 9 + 2, 3 * 9 + 4, 3 * 9 + 6, 3 * 9 + 8, 6 * 9 + 0, 6 * 9 + 2, 6 * 9 + 4, 6 * 9 + 6, 6 * 9 + 8,
        2 * 9 + 1, 2 * 9 + 7, 7 * 9 + 1, 7 * 9 + 7,
    )
    val tick = g.cell * 0.14f
    for (idx in marks) {
        val r = idx / 9
        val c = idx % 9
        val x = g.px(c)
        val y = g.py(r)
        val gap = g.cell * 0.07f
        if (c > 0) {
            drawLine(line, Offset(x - gap - tick, y - gap), Offset(x - gap, y - gap), lw * 0.9f)
            drawLine(line, Offset(x - gap, y - gap - tick), Offset(x - gap, y - gap), lw * 0.9f)
            drawLine(line, Offset(x - gap - tick, y + gap), Offset(x - gap, y + gap), lw * 0.9f)
            drawLine(line, Offset(x - gap, y + gap + tick), Offset(x - gap, y + gap), lw * 0.9f)
        }
        if (c < 8) {
            drawLine(line, Offset(x + gap + tick, y - gap), Offset(x + gap, y - gap), lw * 0.9f)
            drawLine(line, Offset(x + gap, y - gap - tick), Offset(x + gap, y - gap), lw * 0.9f)
            drawLine(line, Offset(x + gap + tick, y + gap), Offset(x + gap, y + gap), lw * 0.9f)
            drawLine(line, Offset(x + gap, y + gap + tick), Offset(x + gap, y + gap), lw * 0.9f)
        }
    }

    // 楚河汉界
    val riverColor = android.graphics.Color.argb(150, 93, 64, 39)
    val rx1 = (g.px(1) + g.px(2)) / 2f
    val rx2 = (g.px(6) + g.px(7)) / 2f
    val ry = g.py(4) + g.cell / 2f
    text.paint.letterSpacing = 0.35f
    text.draw(drawContext.canvas.nativeCanvas, "楚河", rx1, ry, g.cell * 0.52f, riverColor, bold = true)
    text.draw(drawContext.canvas.nativeCanvas, "汉界", rx2, ry, g.cell * 0.52f, riverColor, bold = true)
    text.paint.letterSpacing = 0f
}

private fun DrawScope.drawPiece(g: XiangqiGeometry, text: NativeText, idx: Int, code: Int, selected: Boolean) {
    val cx = g.ix(idx)
    val cy = g.iy(idx)
    val red = XiangqiRules.sideOf(code) == XiangqiRules.RED
    val kind = XiangqiRules.kindOf(code)
    val color = if (red) RED_COLOR else BLACK_COLOR
    val r = g.cell * (if (selected) 0.47f else 0.43f)

    // 选中光环
    if (selected) {
        drawCircle(
            color = GOLD_ACCENT.copy(alpha = 0.9f),
            radius = r + g.cell * 0.075f,
            center = Offset(cx, cy),
            style = Stroke(width = g.cell * 0.06f),
        )
    }
    // 阴影
    drawCircle(
        color = Color(0x30000000),
        radius = r,
        center = Offset(cx + g.cell * 0.02f, cy + g.cell * 0.04f),
    )
    // 棋子底
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF9EA), Color(0xFFF6E7C8), Color(0xFFE9D4A9)),
            center = Offset(cx - r * 0.3f, cy - r * 0.35f),
            radius = r * 1.7f,
        ),
        radius = r,
        center = Offset(cx, cy),
    )
    drawCircle(color = color.copy(alpha = 0.9f), radius = r, center = Offset(cx, cy), style = Stroke(width = g.cell * 0.045f))
    drawCircle(
        color = color.copy(alpha = 0.45f),
        radius = r * 0.80f,
        center = Offset(cx, cy),
        style = Stroke(width = g.cell * 0.022f),
    )
    val glyph = if (red) RED_GLYPHS[kind] else BLACK_GLYPHS[kind]
    text.draw(
        drawContext.canvas.nativeCanvas,
        glyph,
        cx,
        cy,
        g.cell * 0.58f,
        android.graphics.Color.argb(255, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()),
        bold = true,
    )
}