package com.loomy.yiqu.ui.gomoku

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.loomy.yiqu.game.gomoku.GomokuRules

class GomokuGeom(w: Float, h: Float) {
    val cell: Float = minOf(w / 15.25f, h / 15.25f)
    val size: Float = 14f * cell
    val ox: Float = (w - size) / 2f
    val oy: Float = (h - size) / 2f
    fun x(idx: Int): Float = ox + (idx % 15) * cell
    fun y(idx: Int): Float = oy + (idx / 15) * cell
}

@Composable
fun GomokuBoardView(
    board: IntArray,
    lastMove: Int,
    winCells: IntArray?,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val g = GomokuGeom(size.width.toFloat(), size.height.toFloat())
                        val c = ((pos.x - g.ox) / g.cell).toInt()
                        val r = ((pos.y - g.oy) / g.cell).toInt()
                        if (r in 0..14 && c in 0..14) onTap(r * 15 + c)
                    }
                },
        ) {
            val g = GomokuGeom(size.width, size.height)
            drawGomokuBoard(g, board, lastMove, winCells)
        }
    }
}

private fun DrawScope.drawGomokuBoard(g: GomokuGeom, board: IntArray, lastMove: Int, winCells: IntArray?) {
    val pad = g.cell * 0.45f
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFEFD8AE), Color(0xFFE3C58F), Color(0xFFD6B478))),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.size + pad * 2, g.size + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.4f, g.cell * 0.4f),
    )
    drawRoundRect(
        color = Color(0xFF7A5A36).copy(alpha = 0.65f),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.size + pad * 2, g.size + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.4f, g.cell * 0.4f),
        style = Stroke(width = g.cell * 0.05f),
    )
    val line = Color(0xFF4A3418).copy(alpha = 0.75f)
    val lw = g.cell * 0.035f
    for (i in 0..14) {
        drawLine(line, Offset(g.x(i * 15), g.y(i * 15)), Offset(g.x(14 + i * 15), g.y(14 + i * 15)), lw)
        drawLine(line, Offset(g.x(i), g.y(i)), Offset(g.x(i + 14 * 15), g.y(i + 14 * 15)), lw)
    }
    // 星位
    for (p in intArrayOf(3 * 15 + 3, 3 * 15 + 11, 11 * 15 + 3, 11 * 15 + 11, 7 * 15 + 7)) {
        drawCircle(line, g.cell * 0.11f, Offset(g.x(p), g.y(p)))
    }
    // 棋子
    val r = g.cell * 0.44f
    for (i in 0 until 225) {
        val v = board[i]
        if (v == 0) continue
        val cx = g.x(i)
        val cy = g.y(i)
        drawCircle(Color(0x33000000), r, Offset(cx + g.cell * 0.04f, cy + g.cell * 0.06f))
        if (v == 1) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF6C6C6C), Color(0xFF2A2A2A), Color(0xFF0C0C0C)), Offset(cx - r * 0.35f, cy - r * 0.4f), r * 1.9f),
                r, Offset(cx, cy),
            )
            drawCircle(Color(0xFF050505), r, Offset(cx, cy), style = Stroke(g.cell * 0.03f))
        } else {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF5F2E8), Color(0xFFCFC8B5)), Offset(cx - r * 0.35f, cy - r * 0.4f), r * 1.9f),
                r, Offset(cx, cy),
            )
            drawCircle(Color(0xFF8E8775).copy(alpha = 0.75f), r, Offset(cx, cy), style = Stroke(g.cell * 0.04f))
        }
    }
    // 最后一手（小圆点）
    if (lastMove >= 0 && board[lastMove] != 0) {
        val cx = g.x(lastMove)
        val cy = g.y(lastMove)
        val black = board[lastMove] == 1
        drawCircle(if (black) Color(0xFFF2E9D8) else Color(0xFF23201C), g.cell * 0.12f, Offset(cx, cy))
    }
    // 连五高亮
    if (winCells != null) {
        for (c in winCells) {
            drawCircle(Color(0xFFE8B43F), g.cell * 0.50f, Offset(g.x(c), g.y(c)), style = Stroke(g.cell * 0.07f))
        }
    }
}