package com.loomy.yiqu.ui.tictactoe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput

private val TTT_X = Color(0xFFB3392E)
private val TTT_O = Color(0xFF2F5C8A)

private class TttGeom(w: Float, h: Float) {
    val cell: Float = minOf(w, h) / 3.7f
    val ox: Float = (w - 3 * cell) / 2f
    val oy: Float = (h - 3 * cell) / 2f
    fun cx(i: Int): Float = ox + (i % 3 + 0.5f) * cell
    fun cy(i: Int): Float = oy + (i / 3 + 0.5f) * cell
}

@Composable
fun TttBoardView(
    board: IntArray,
    lastMove: Int,
    winLine: IntArray?,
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
                        val g = TttGeom(size.width.toFloat(), size.height.toFloat())
                        val c = ((pos.x - g.ox) / g.cell).toInt()
                        val r = ((pos.y - g.oy) / g.cell).toInt()
                        if (r in 0..2 && c in 0..2) onTap(r * 3 + c)
                    }
                },
        ) {
            val g = TttGeom(size.width, size.height)
            drawTttBoard(g, board, lastMove, winLine)
        }
    }
}

private fun DrawScope.drawTttBoard(g: TttGeom, board: IntArray, lastMove: Int, winLine: IntArray?) {
    val pad = g.cell * 0.22f
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFF7EFD9), Color(0xFFEFE1C0), Color(0xFFE6D4AB))),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.cell * 3 + pad * 2, g.cell * 3 + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.28f, g.cell * 0.28f),
    )
    drawRoundRect(
        color = Color(0xFF7A6338).copy(alpha = 0.6f),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.cell * 3 + pad * 2, g.cell * 3 + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.28f, g.cell * 0.28f),
        style = Stroke(g.cell * 0.045f),
    )
    val line = Color(0xFF5A4A2E).copy(alpha = 0.8f)
    val lw = g.cell * 0.06f
    for (i in 1..2) {
        drawLine(line, Offset(g.ox + i * g.cell, g.oy + g.cell * 0.10f), Offset(g.ox + i * g.cell, g.oy + 2.9f * g.cell), lw, cap = StrokeCap.Round)
        drawLine(line, Offset(g.ox + g.cell * 0.10f, g.oy + i * g.cell), Offset(g.ox + 2.9f * g.cell, g.oy + i * g.cell), lw, cap = StrokeCap.Round)
    }
    // 取胜连线
    if (winLine != null) {
        drawLine(
            Color(0xFFE8B43F).copy(alpha = 0.9f),
            Offset(g.cx(winLine[0]), g.cy(winLine[0])),
            Offset(g.cx(winLine[2]), g.cy(winLine[2])),
            g.cell * 0.13f, cap = StrokeCap.Round,
        )
    }
    // 棋子
    for (i in 0..8) {
        val v = board[i]
        if (v == 0) continue
        val cx = g.cx(i)
        val cy = g.cy(i)
        val r = g.cell * 0.30f
        if (v == 1) {
            val d = r * 0.78f
            drawLine(TTT_X, Offset(cx - d, cy - d), Offset(cx + d, cy + d), g.cell * 0.11f, cap = StrokeCap.Round)
            drawLine(TTT_X, Offset(cx + d, cy - d), Offset(cx - d, cy + d), g.cell * 0.11f, cap = StrokeCap.Round)
        } else {
            drawCircle(TTT_O, r, Offset(cx, cy), style = Stroke(width = g.cell * 0.11f))
        }
    }
    // 最后一手标记
    if (lastMove >= 0 && board[lastMove] != 0) {
        drawCircle(Color(0xFFD9952B), g.cell * 0.40f, Offset(g.cx(lastMove), g.cy(lastMove)), style = Stroke(width = g.cell * 0.04f))
    }
}