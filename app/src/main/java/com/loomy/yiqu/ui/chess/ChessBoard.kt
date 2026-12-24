package com.loomy.yiqu.ui.chess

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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.loomy.yiqu.game.chess.ChessRules
import com.loomy.yiqu.ui.common.NativeText

private val LIGHT_SQ = Color(0xFFEFD9B4)
private val DARK_SQ = Color(0xFFB08055)
private val WHITE_PIECE = Color(0xFFFFF9EC)
private val BLACK_PIECE = Color(0xFF2B2520)

private val GLYPHS = arrayOf("\u265A", "\u265B", "\u265C", "\u265D", "\u265E", "\u265F") // ♚♛♜♝♞♟（实心字形，两侧共用）

class ChessGeom(val w: Float, val h: Float, val flip: Boolean = false) {
    val cell: Float = minOf(w / 8.72f, h / 8.72f)
    val size: Float = cell * 8f
    val ox: Float = (w - size) / 2f
    val oy: Float = (h - size) / 2f
    private fun vc(sq: Int): Int = if (flip) 7 - (sq and 7) else sq and 7
    private fun vr(sq: Int): Int = if (flip) 7 - (sq ushr 3) else sq ushr 3
    fun x(sq: Int): Float = ox + vc(sq) * cell + cell / 2f
    fun y(sq: Int): Float = oy + vr(sq) * cell + cell / 2f
    fun left(sq: Int): Float = ox + vc(sq) * cell
    fun top(sq: Int): Float = oy + vr(sq) * cell
    fun sqAt(r: Int, c: Int): Int = if (flip) (7 - r) * 8 + (7 - c) else r * 8 + c
}

@Composable
fun ChessBoardView(
    board: IntArray,
    selected: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
    checkedKing: Int,
    enabled: Boolean,
    onTap: (Int) -> Unit,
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
                        val g = ChessGeom(size.width.toFloat(), size.height.toFloat(), flip)
                        val c = ((pos.x - g.ox) / g.cell).toInt()
                        val r = ((pos.y - g.oy) / g.cell).toInt()
                        if (r in 0..7 && c in 0..7) onTap(g.sqAt(r, c))
                    }
                },
        ) {
            val g = ChessGeom(size.width, size.height, flip)
            drawChessBoard(g, text, board, selected, targets, lastFrom, lastTo, checkedKing)
        }
    }
}

private fun DrawScope.drawChessBoard(
    g: ChessGeom, text: NativeText, board: IntArray, selected: Int, targets: IntArray,
    lastFrom: Int, lastTo: Int, checkedKing: Int,
) {
    val pad = g.cell * 0.30f
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFE9D3AC), Color(0xFFD8B883))),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.size + pad * 2, g.size + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.3f, g.cell * 0.3f),
    )
    drawRoundRect(
        color = Color(0xFF6B4A2B).copy(alpha = 0.65f),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.size + pad * 2, g.size + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.3f, g.cell * 0.3f),
        style = Stroke(g.cell * 0.04f),
    )
    // 格子
    for (r in 0..7) for (c in 0..7) {
        val light = (r + c) % 2 == 0
        drawRect(
            color = if (light) LIGHT_SQ else DARK_SQ,
            topLeft = Offset(g.ox + c * g.cell, g.oy + r * g.cell),
            size = Size(g.cell, g.cell),
        )
    }
    // 坐标
    val labelColor = android.graphics.Color.argb(150, 70, 48, 28)
    for (c in 0..7) {
        text.draw(drawContext.canvas.nativeCanvas, ('a' + c).toString(), g.ox + c * g.cell + g.cell / 2f, g.oy + g.size + pad * 0.62f, g.cell * 0.28f, labelColor, bold = false, serifFont = false)
        text.draw(drawContext.canvas.nativeCanvas, (8 - c).toString(), g.ox - pad * 0.62f, g.oy + c * g.cell + g.cell / 2f, g.cell * 0.28f, labelColor, bold = false, serifFont = false)
    }
    // 上一步
    val hl = Color(0xFFE8B84B)
    for (sq in intArrayOf(lastFrom, lastTo)) {
        if (sq < 0) continue
        drawRect(hl.copy(alpha = 0.38f), Offset(g.left(sq), g.top(sq)), Size(g.cell, g.cell))
    }
    // 被将军的王
    if (checkedKing >= 0) {
        val sq = checkedKing
        drawRect(Color(0xFFD53A2E).copy(alpha = 0.55f), Offset(g.left(sq), g.top(sq)), Size(g.cell, g.cell))
    }
    // 选中
    if (selected >= 0) {
        drawRect(hl.copy(alpha = 0.6f), Offset(g.left(selected), g.top(selected)), Size(g.cell, g.cell))
    }
    // 可走目标
    for (t in targets) {
        val cx = g.x(t)
        val cy = g.y(t)
        if (board[t] == 0) {
            drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.7f), g.cell * 0.13f, Offset(cx, cy))
        } else {
            drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.85f), g.cell * 0.44f, Offset(cx, cy), style = Stroke(g.cell * 0.07f))
        }
    }
    // 棋子
    for (sq in 0..63) {
        val code = board[sq]
        if (code == 0) continue
        val side = ChessRules.sideOf(code)
        val kind = ChessRules.kindOf(code)
        val glyph = GLYPHS[kind]
        val cx = g.x(sq)
        val cy = g.y(sq)
        if (side == ChessRules.WHITE) {
            text.drawOutlined(
                drawContext.canvas.nativeCanvas, glyph, cx, cy + g.cell * 0.03f, g.cell * 0.84f,
                fillColor = android.graphics.Color.argb(255, 255, 250, 238),
                strokeColor = android.graphics.Color.argb(255, 43, 37, 32),
                strokeWidth = g.cell * 0.045f,
                symbolsFont = true,
            )
        } else {
            text.drawOutlined(
                drawContext.canvas.nativeCanvas, glyph, cx, cy + g.cell * 0.03f, g.cell * 0.84f,
                fillColor = android.graphics.Color.argb(255, 43, 37, 32),
                strokeColor = android.graphics.Color.argb(255, 18, 15, 13),
                strokeWidth = g.cell * 0.03f,
                symbolsFont = true,
            )
        }
    }
}