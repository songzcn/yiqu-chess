package com.loomy.yiqu.ui.dsq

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
import com.loomy.yiqu.game.dsq.DsqRules
import com.loomy.yiqu.ui.common.NativeText

private val DSQ_RED = Color(0xFFB3392E)
private val DSQ_BLUE = Color(0xFF2F5C8A)

class DsqGeom(val w: Float, val h: Float, val flip: Boolean = false) {
    val cell: Float = minOf(w / 7.7f, h / 9.7f)
    val ox: Float = (w - 7 * cell) / 2f
    val oy: Float = (h - 9 * cell) / 2f
    private fun vc(idx: Int): Int = if (flip) 6 - (idx % 7) else idx % 7
    private fun vr(idx: Int): Int = if (flip) 8 - (idx / 7) else idx / 7
    fun x(idx: Int): Float = ox + (vc(idx) + 0.5f) * cell
    fun y(idx: Int): Float = oy + (vr(idx) + 0.5f) * cell
    fun idxAt(r: Int, c: Int): Int = if (flip) (8 - r) * 7 + (6 - c) else r * 7 + c
}

@Composable
fun DsqBoardView(
    board: IntArray,
    selected: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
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
                        val g = DsqGeom(size.width.toFloat(), size.height.toFloat(), flip)
                        val c = ((pos.x - g.ox) / g.cell).toInt()
                        val r = ((pos.y - g.oy) / g.cell).toInt()
                        if (r in 0..8 && c in 0..6) onTap(g.idxAt(r, c))
                    }
                },
        ) {
            val g = DsqGeom(size.width, size.height, flip)
            drawDsqBoard(g, text, board, selected, targets, lastFrom, lastTo)
        }
    }
}

private fun DrawScope.drawDsqBoard(
    g: DsqGeom, text: NativeText, board: IntArray, selected: Int, targets: IntArray, lastFrom: Int, lastTo: Int,
) {
    val pad = g.cell * 0.32f
    val left = g.ox - pad
    val top = g.oy - pad
    val bw = 7 * g.cell + pad * 2
    val bh = 9 * g.cell + pad * 2
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFF1E6C8), Color(0xFFE5D5AC), Color(0xFFD9C69A))),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(g.cell * 0.3f, g.cell * 0.3f),
    )
    drawRoundRect(
        color = Color(0xFF7A6338).copy(alpha = 0.65f),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(g.cell * 0.3f, g.cell * 0.3f),
        style = Stroke(width = g.cell * 0.045f),
    )
    // 河流
    for (i in 0..62) {
        if (!DsqRules.WATER[i]) continue
        val r = i / 7
        val c = i % 7
        val x0 = g.ox + c * g.cell
        val y0 = g.oy + r * g.cell
        drawRoundRect(
            color = Color(0xFF9CC3DE).copy(alpha = 0.85f),
            topLeft = Offset(x0 + g.cell * 0.04f, y0 + g.cell * 0.04f),
            size = Size(g.cell * 0.92f, g.cell * 0.92f),
            cornerRadius = CornerRadius(g.cell * 0.16f, g.cell * 0.16f),
        )
        // 波纹
        val wy = y0 + g.cell * 0.55f
        drawLine(Color(0xFFFFFFFF).copy(alpha = 0.55f), Offset(x0 + g.cell * 0.22f, wy), Offset(x0 + g.cell * 0.78f, wy), g.cell * 0.05f)
    }
    // 网格线
    val line = Color(0xFF7A6338).copy(alpha = 0.42f)
    for (i in 0..9) drawLine(line, Offset(g.ox, g.oy + i * g.cell), Offset(g.ox + 7 * g.cell, g.oy + i * g.cell), g.cell * 0.025f)
    for (i in 0..7) drawLine(line, Offset(g.ox + i * g.cell, g.oy), Offset(g.ox + i * g.cell, g.oy + 9 * g.cell), g.cell * 0.025f)
    // 陷阱、兽穴
    for (i in 0..62) {
        val cx = g.x(i)
        val cy = g.y(i)
        val isTopTrap = DsqRules.TRAP_TOP[i]
        val isBottomTrap = DsqRules.TRAP_BOTTOM[i]
        if (isTopTrap || isBottomTrap) {
            val col = if (isTopTrap) DSQ_BLUE else DSQ_RED
            drawCircle(col.copy(alpha = 0.12f), g.cell * 0.40f, Offset(cx, cy))
            drawCircle(col.copy(alpha = 0.7f), g.cell * 0.40f, Offset(cx, cy), style = Stroke(g.cell * 0.05f))
            if (board[i] == 0) {
                text.draw(drawContext.canvas.nativeCanvas, "陷", cx, cy, g.cell * 0.32f, android.graphics.Color.argb(150, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()))
            }
        }
        if (i == DsqRules.DEN_TOP || i == DsqRules.DEN_BOTTOM) {
            val col = if (i == DsqRules.DEN_TOP) DSQ_BLUE else DSQ_RED
            val s = g.cell * 0.80f
            drawRoundRect(col.copy(alpha = 0.18f), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(g.cell * 0.14f, g.cell * 0.14f))
            drawRoundRect(col.copy(alpha = 0.75f), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(g.cell * 0.14f, g.cell * 0.14f), style = Stroke(g.cell * 0.05f))
            text.draw(drawContext.canvas.nativeCanvas, "穴", cx, cy, g.cell * 0.36f, android.graphics.Color.argb(170, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()))
        }
    }
    // 上一步落点
    val gold = Color(0xFFD9952B)
    if (lastFrom >= 0) drawCircle(gold.copy(alpha = 0.8f), g.cell * 0.46f, Offset(g.x(lastFrom), g.y(lastFrom)), style = Stroke(g.cell * 0.05f))
    if (lastTo >= 0) drawCircle(gold.copy(alpha = 0.95f), g.cell * 0.46f, Offset(g.x(lastTo), g.y(lastTo)), style = Stroke(g.cell * 0.06f))
    // 选中与落点
    if (selected >= 0) drawCircle(gold, g.cell * 0.5f, Offset(g.x(selected), g.y(selected)), style = Stroke(g.cell * 0.06f))
    for (t in targets) {
        if (board[t] == 0) drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.72f), g.cell * 0.11f, Offset(g.x(t), g.y(t)))
        else drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.85f), g.cell * 0.46f, Offset(g.x(t), g.y(t)), style = Stroke(g.cell * 0.07f))
    }
    // 棋子
    for (i in 0..62) {
        val code = board[i]
        if (code == 0) continue
        val side = DsqRules.sideOf(code)
        val rank = DsqRules.rankOf(code)
        val cx = g.x(i)
        val cy = g.y(i)
        val col = if (side == 0) DSQ_RED else DSQ_BLUE
        val radius = g.cell * 0.40f
        drawCircle(Color(0x33000000), radius, Offset(cx + g.cell * 0.02f, cy + g.cell * 0.04f))
        drawCircle(
            Brush.radialGradient(
                if (side == 0) listOf(Color(0xFFFFF8EA), Color(0xFFF4E0C2)) else listOf(Color(0xFFF7FAFD), Color(0xFFD9E6F2)),
                Offset(cx - radius * 0.3f, cy - radius * 0.35f), radius * 1.8f,
            ),
            radius, Offset(cx, cy),
        )
        drawCircle(col, radius, Offset(cx, cy), style = Stroke(g.cell * 0.055f))
        text.draw(
            drawContext.canvas.nativeCanvas, DsqRules.NAMES[rank], cx, cy, g.cell * 0.52f,
            android.graphics.Color.argb(255, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()),
        )
    }
}