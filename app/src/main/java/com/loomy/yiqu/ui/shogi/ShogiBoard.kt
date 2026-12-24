package com.loomy.yiqu.ui.shogi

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.loomy.yiqu.game.shogi.ShogiRules
import com.loomy.yiqu.ui.common.NativeText

private val SHOGI_LINE = Color(0xFF4A3418)
private val SHOGI_SIDE0_BORDER = Color(0xFF5B4023)
private val SHOGI_SIDE1_BORDER = Color(0xFF7A3324)

class ShogiGeom(val w: Float, val h: Float, val flip: Boolean = false) {
    val cell: Float = minOf(w / 9.78f, h / 9.78f)
    val size: Float = cell * 9f
    val ox: Float = (w - size) / 2f
    val oy: Float = (h - size) / 2f
    private fun vc(sq: Int): Int = if (flip) 8 - (sq % 9) else sq % 9
    private fun vr(sq: Int): Int = if (flip) 8 - (sq / 9) else sq / 9
    fun x(sq: Int): Float = ox + vc(sq) * cell + cell / 2f
    fun y(sq: Int): Float = oy + vr(sq) * cell + cell / 2f
    fun left(sq: Int): Float = ox + vc(sq) * cell
    fun top(sq: Int): Float = oy + vr(sq) * cell
    fun sqAt(r: Int, c: Int): Int = if (flip) (8 - r) * 9 + (8 - c) else r * 9 + c
}

@Composable
fun ShogiBoardView(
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
                        val g = ShogiGeom(size.width.toFloat(), size.height.toFloat(), flip)
                        val c = ((pos.x - g.ox) / g.cell).toInt()
                        val r = ((pos.y - g.oy) / g.cell).toInt()
                        if (r in 0..8 && c in 0..8) onTap(g.sqAt(r, c))
                    }
                },
        ) {
            val g = ShogiGeom(size.width, size.height, flip)
            drawShogiBoard(g, text, board, selected, targets, lastFrom, lastTo, checkedKing)
        }
    }
}

private fun DrawScope.drawShogiBoard(
    g: ShogiGeom, text: NativeText, board: IntArray, selected: Int, targets: IntArray,
    lastFrom: Int, lastTo: Int, checkedKing: Int,
) {
    val pad = g.cell * 0.32f
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFEBD3A2), Color(0xFFDDBD80), Color(0xFFD2AC6C))),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.size + pad * 2, g.size + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.22f, g.cell * 0.22f),
    )
    drawRoundRect(
        color = Color(0xFF6B4A2B).copy(alpha = 0.7f),
        topLeft = Offset(g.ox - pad, g.oy - pad),
        size = Size(g.size + pad * 2, g.size + pad * 2),
        cornerRadius = CornerRadius(g.cell * 0.22f, g.cell * 0.22f),
        style = Stroke(g.cell * 0.045f),
    )
    // 网格
    val lw = g.cell * 0.035f
    for (i in 0..9) {
        drawLine(SHOGI_LINE, Offset(g.ox, g.oy + i * g.cell), Offset(g.ox + g.size, g.oy + i * g.cell), lw)
        drawLine(SHOGI_LINE, Offset(g.ox + i * g.cell, g.oy), Offset(g.ox + i * g.cell, g.oy + g.size), lw)
    }
    // 星位
    for (r in intArrayOf(3, 6)) for (c in intArrayOf(3, 6)) {
        drawCircle(SHOGI_LINE, g.cell * 0.085f, Offset(g.ox + c * g.cell, g.oy + r * g.cell))
    }
    // 坐标（筋 9..1 在上方，段 一..九 在左侧）
    val rankKanji = arrayOf("一", "二", "三", "四", "五", "六", "七", "八", "九")
    val labelColor = android.graphics.Color.argb(160, 74, 52, 24)
    for (c in 0..8) {
        text.draw(drawContext.canvas.nativeCanvas, (9 - c).toString(), g.ox + c * g.cell + g.cell / 2f, g.oy - pad * 0.62f, g.cell * 0.30f, labelColor, bold = false, serifFont = false)
    }
    for (r in 0..8) {
        text.draw(drawContext.canvas.nativeCanvas, rankKanji[r], g.ox - pad * 0.62f, g.oy + r * g.cell + g.cell / 2f, g.cell * 0.30f, labelColor, bold = false, serifFont = true)
    }
    // 高亮
    val hl = Color(0xFFE8B84B)
    fun cellRect(sq: Int): Pair<Offset, Size> = Offset(g.left(sq), g.top(sq)) to Size(g.cell, g.cell)
    if (lastFrom >= 0) drawRect(hl.copy(alpha = 0.35f), cellRect(lastFrom).first, cellRect(lastFrom).second)
    if (lastTo >= 0) drawRect(hl.copy(alpha = 0.42f), cellRect(lastTo).first, cellRect(lastTo).second)
    if (checkedKing >= 0) drawRect(Color(0xFFD53A2E).copy(alpha = 0.5f), cellRect(checkedKing).first, cellRect(checkedKing).second)
    if (selected >= 0) drawRect(hl.copy(alpha = 0.65f), cellRect(selected).first, cellRect(selected).second)
    for (t in targets) {
        val cx = g.x(t)
        val cy = g.y(t)
        if (board[t] == 0) {
            drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.72f), g.cell * 0.12f, Offset(cx, cy))
        } else {
            drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.85f), g.cell * 0.44f, Offset(cx, cy), style = Stroke(g.cell * 0.07f))
        }
    }
    // 棋子
    for (sq in 0..80) {
        val code = board[sq]
        if (code == 0) continue
        val side = ShogiRules.sideOf(code)
        val type = ShogiRules.typeOf(code)
        drawShogiPiece(g, text, sq, side, type)
    }
}

private fun DrawScope.drawShogiPiece(g: ShogiGeom, text: NativeText, sq: Int, side: Int, type: Int) {
    val cx = g.x(sq)
    val cy = g.y(sq)
    val c = g.cell
    val half = c * 0.44f

    fun piecePath(px: Float, py: Float): Path {
        val p = Path()
        p.moveTo(px, py - half * 1.02f)
        p.lineTo(px + half * 0.80f, py - half * 0.50f)
        p.lineTo(px + half * 0.98f, py + half * 0.78f)
        p.lineTo(px - half * 0.98f, py + half * 0.78f)
        p.lineTo(px - half * 0.80f, py - half * 0.50f)
        p.close()
        return p
    }

    val upSide = if (g.flip) 1 else 0 // 屏幕下方（朝上指）的一方
    val angle = if (side == upSide) 0f else 180f
    // 阴影
    drawPath(piecePath(cx, cy + c * 0.035f), Color(0x33000000))
    rotate(angle, Offset(cx, cy)) {
        drawPath(
            piecePath(cx, cy),
            brush = Brush.linearGradient(
                if (side == 0) listOf(Color(0xFFFFF5E0), Color(0xFFF0D9AC)) else listOf(Color(0xFFF5E2BA), Color(0xFFE2C58E)),
                start = Offset(cx, cy - half),
                end = Offset(cx, cy + half),
            ),
        )
        drawPath(piecePath(cx, cy), if (side == 0) SHOGI_SIDE0_BORDER else SHOGI_SIDE1_BORDER, style = Stroke(width = c * 0.045f))
    }
    // 文字（后手棋子旋转 180°）
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    if (side != upSide) canvas.rotate(180f, cx, cy)
    val color = if (side == 0) android.graphics.Color.argb(255, 43, 33, 24) else android.graphics.Color.argb(255, 140, 46, 30)
    text.draw(canvas, ShogiRules.KANJI[type], cx, cy + c * 0.05f, c * 0.50f, color, bold = true, serifFont = true)
    canvas.restore()
}
