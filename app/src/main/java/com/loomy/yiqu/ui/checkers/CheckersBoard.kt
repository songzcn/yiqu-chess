package com.loomy.yiqu.ui.checkers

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
import com.loomy.yiqu.game.checkers.CheckerBoard

private val CHK_RED = Color(0xFFC0392B)
private val CHK_BLUE = Color(0xFF2F5C8A)

object CheckerArt {
    val PX = FloatArray(CheckerBoard.N) { CheckerBoard.xs[it] + 0.5f * CheckerBoard.ys[it] }
    val PY = FloatArray(CheckerBoard.N) { CheckerBoard.ys[it] * 0.8660254f }
    val XMIN = PX.minOrNull() ?: 0f
    val XMAX = PX.maxOrNull() ?: 0f
    val YMIN = PY.minOrNull() ?: 0f
    val YMAX = PY.maxOrNull() ?: 0f
}

class CheckerGeom(w: Float, h: Float, val flip: Boolean = false) {
    val scale: Float = minOf(w / (CheckerArt.XMAX - CheckerArt.XMIN + 1.4f), h / (CheckerArt.YMAX - CheckerArt.YMIN + 1.4f))
    val ox: Float = w / 2f - (CheckerArt.XMAX + CheckerArt.XMIN) / 2f * scale
    val oy: Float = h / 2f - (CheckerArt.YMAX + CheckerArt.YMIN) / 2f * scale
    private val sgn: Float = if (flip) -1f else 1f
    fun cx(i: Int): Float = ox + sgn * CheckerArt.PX[i] * scale
    fun cy(i: Int): Float = oy + sgn * CheckerArt.PY[i] * scale
}

@Composable
fun CheckersBoardView(
    cells: IntArray,
    selected: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    flip: Boolean = false,
) {
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, flip) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val g = CheckerGeom(size.width.toFloat(), size.height.toFloat(), flip)
                        var best = -1
                        var bestD = Float.MAX_VALUE
                        for (i in 0 until CheckerBoard.N) {
                            val dx = pos.x - g.cx(i)
                            val dy = pos.y - g.cy(i)
                            val d = dx * dx + dy * dy
                            if (d < bestD) {
                                bestD = d
                                best = i
                            }
                        }
                        if (best >= 0 && bestD <= (g.scale * 0.55f) * (g.scale * 0.55f)) onTap(best)
                    }
                },
        ) {
            val g = CheckerGeom(size.width, size.height, flip)
            drawCheckersBoard(g, cells, selected, targets, lastFrom, lastTo)
        }
    }
}

private fun DrawScope.drawCheckersBoard(
    g: CheckerGeom, cells: IntArray, selected: Int, targets: IntArray, lastFrom: Int, lastTo: Int,
) {
    val s = g.scale
    // 底板
    val padX = s * 0.9f
    val padY = s * 0.9f
    val left = g.ox + CheckerArt.XMIN * s - padX
    val top = g.oy + CheckerArt.YMIN * s - padY
    val bw = (CheckerArt.XMAX - CheckerArt.XMIN) * s + padX * 2
    val bh = (CheckerArt.YMAX - CheckerArt.YMIN) * s + padY * 2
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFF3ECDA), Color(0xFFE9DFC2), Color(0xFFDFD0AB))),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(s * 0.6f, s * 0.6f),
    )
    drawRoundRect(
        color = Color(0xFF7A6338).copy(alpha = 0.55f),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(s * 0.6f, s * 0.6f),
        style = Stroke(width = s * 0.07f),
    )
    // 两个目标角底色
    for (t in CheckerBoard.tipBottom) {
        drawCircle(CHK_RED.copy(alpha = 0.10f), s * 0.46f, Offset(g.cx(t), g.cy(t)))
    }
    for (t in CheckerBoard.tipTop) {
        drawCircle(CHK_BLUE.copy(alpha = 0.10f), s * 0.46f, Offset(g.cx(t), g.cy(t)))
    }
    // 孔位
    for (i in 0 until CheckerBoard.N) {
        val cx = g.cx(i)
        val cy = g.cy(i)
        drawCircle(Color(0xFFFFF9EC).copy(alpha = 0.75f), s * 0.36f, Offset(cx, cy))
        drawCircle(Color(0xFF7A6338).copy(alpha = 0.42f), s * 0.36f, Offset(cx, cy), style = Stroke(width = s * 0.045f))
    }
    // 上一步落点
    val gold = Color(0xFFD9952B)
    if (lastFrom >= 0) drawCircle(gold.copy(alpha = 0.85f), s * 0.43f, Offset(g.cx(lastFrom), g.cy(lastFrom)), style = Stroke(s * 0.06f))
    if (lastTo >= 0) drawCircle(gold, s * 0.43f, Offset(g.cx(lastTo), g.cy(lastTo)), style = Stroke(s * 0.07f))
    // 选中与落点
    if (selected >= 0) drawCircle(gold, s * 0.46f, Offset(g.cx(selected), g.cy(selected)), style = Stroke(s * 0.075f))
    for (t in targets) {
        drawCircle(Color(0xFF2F6F5E).copy(alpha = 0.72f), s * 0.13f, Offset(g.cx(t), g.cy(t)))
    }
    // 棋子
    for (i in 0 until CheckerBoard.N) {
        val v = cells[i]
        if (v == 0) continue
        val cx = g.cx(i)
        val cy = g.cy(i)
        val r = s * 0.34f
        val base = if (v == 1) CHK_RED else CHK_BLUE
        drawCircle(Color(0x33000000), r, Offset(cx + s * 0.03f, cy + s * 0.05f))
        drawCircle(
            Brush.radialGradient(
                colors = listOf(base.copy(alpha = 0.95f).let { Color(0xFFF2B6AE) }.let { if (v == 1) it else Color(0xFFA8C6E0) }, base, base.copy(alpha = 0.85f)),
                center = Offset(cx - r * 0.35f, cy - r * 0.4f),
                radius = r * 1.9f,
            ),
            r, Offset(cx, cy),
        )
        drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.75f), r * 0.30f, Offset(cx - r * 0.32f, cy - r * 0.36f))
        drawCircle(base.copy(alpha = 0.9f), r, Offset(cx, cy), style = Stroke(s * 0.035f))
    }
}