package com.loomy.yiqu.ui.junqi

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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import com.loomy.yiqu.game.junqi.JunqiState
import com.loomy.yiqu.game.junqi.JunqiType
import com.loomy.yiqu.ui.common.NativeText
import kotlin.math.roundToInt

fun seatColor(seat: Int): Color = when (seat) {
    0 -> Color(0xFFB3392E)
    1 -> Color(0xFF2F5C8A)
    2 -> Color(0xFF3F7A4B)
    else -> Color(0xFF6B4A8A)
}

private class JunqiGeom(w: Float, h: Float, gridW: Int, gridH: Int) {
    val unit: Float = minOf(w / (gridW - 1 + 0.95f), h / (gridH - 1 + 0.95f))
    val ox: Float = (w - (gridW - 1) * unit) / 2f
    val oy: Float = (h - (gridH - 1) * unit) / 2f
}

@Composable
fun JunqiBoardView(
    state: JunqiState,
    viewerSeat: Int,
    rotated: Boolean = false,
    selectedFrom: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
    enabled: Boolean,
    onTapPoint: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    val spec = state.spec
    val lookup = remember(spec) {
        IntArray(spec.gridW * spec.gridH) { -1 }.also { arr ->
            for (i in 0 until spec.count) arr[spec.y[i] * spec.gridW + spec.x[i]] = i
        }
    }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(spec, enabled, rotated) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { raw ->
                        val pos = if (rotated) Offset(size.width - raw.x, size.height - raw.y) else raw
                        val g = JunqiGeom(size.width.toFloat(), size.height.toFloat(), spec.gridW, spec.gridH)
                        val gx = ((pos.x - g.ox) / g.unit).roundToInt()
                        val gy = ((pos.y - g.oy) / g.unit).roundToInt()
                        if (gx in 0 until spec.gridW && gy in 0 until spec.gridH) {
                            val idx = lookup[gy * spec.gridW + gx]
                            if (idx >= 0) {
                                val cx = g.ox + spec.x[idx] * g.unit
                                val cy = g.oy + spec.y[idx] * g.unit
                                val dx = pos.x - cx
                                val dy = pos.y - cy
                                val lim = g.unit * 0.58f
                                if (dx * dx + dy * dy <= lim * lim) onTapPoint(idx)
                            }
                        }
                    }
                },
        ) {
            val g = JunqiGeom(size.width, size.height, spec.gridW, spec.gridH)
            if (rotated) {
                rotate(180f, pivot = Offset(size.width / 2f, size.height / 2f)) {
                    drawJunqiBoard(state, g, text)
                    drawJunqiMarks(state, g, selectedFrom, targets, lastFrom, lastTo)
                    drawJunqiPieces(state, g, text, viewerSeat, selectedFrom)
                }
            } else {
                drawJunqiBoard(state, g, text)
                drawJunqiMarks(state, g, selectedFrom, targets, lastFrom, lastTo)
                drawJunqiPieces(state, g, text, viewerSeat, selectedFrom)
            }
        }
    }
}

private fun DrawScope.drawJunqiBoard(state: JunqiState, g: JunqiGeom, text: NativeText) {
    val spec = state.spec
    val u = g.unit
    val left = g.ox - u * 0.45f
    val top = g.oy - u * 0.45f
    val bw = (spec.gridW - 1) * u + u * 0.9f
    val bh = (spec.gridH - 1) * u + u * 0.9f
    val corner = CornerRadius(u * 0.35f, u * 0.35f)
    // 底板
    drawRoundRect(
        brush = Brush.verticalGradient(
            if (spec.four) listOf(Color(0xFFE1D7B4), Color(0xFFD3C79E), Color(0xFFC6B98C))
            else listOf(Color(0xFFEDE2C2), Color(0xFFDFD0A6), Color(0xFFD2C193))
        ),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = corner,
    )
    drawRoundRect(
        color = Color(0xFF6B6644).copy(alpha = 0.55f),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = corner,
        style = Stroke(width = u * 0.045f),
    )
    // 4 人局：九宫淡框
    if (spec.four) {
        val x0 = g.ox + 6 * u
        val y0 = g.oy + 6 * u
        val x1 = g.ox + 10 * u
        val y1 = g.oy + 10 * u
        drawRoundRect(
            color = Color(0xFF6B6644).copy(alpha = 0.10f),
            topLeft = Offset(x0 - u * 0.5f, y0 - u * 0.5f),
            size = Size(x1 - x0 + u, y1 - y0 + u),
            cornerRadius = CornerRadius(u * 0.2f, u * 0.2f),
        )
        drawRoundRect(
            color = Color(0xFF6B6644).copy(alpha = 0.28f),
            topLeft = Offset(x0 - u * 0.5f, y0 - u * 0.5f),
            size = Size(x1 - x0 + u, y1 - y0 + u),
            cornerRadius = CornerRadius(u * 0.2f, u * 0.2f),
            style = Stroke(width = u * 0.035f),
        )
    }

    fun px(i: Int) = g.ox + spec.x[i] * u
    fun py(i: Int) = g.oy + spec.y[i] * u

    // 公路
    val road = Color(0xFF4B4A32).copy(alpha = 0.55f)
    val rw = u * 0.035f
    for (i in 0 until spec.count) {
        for (j in spec.roadNb[i]) {
            if (j <= i) continue
            drawLine(road, Offset(px(i), py(i)), Offset(px(j), py(j)), rw, cap = StrokeCap.Round)
        }
    }
    // 铁路（双线 + 虚线枕木）
    for (line in spec.railLines) {
        for (k in 0 until line.size - 1) {
            val a = line[k]
            val b = line[k + 1]
            val pa = Offset(px(a), py(a))
            val pb = Offset(px(b), py(b))
            drawLine(Color(0xFF4B4A32), pa, pb, u * 0.115f, cap = StrokeCap.Round)
            drawLine(
                color = Color(0xFFEDE2C2),
                start = pa,
                end = pb,
                strokeWidth = u * 0.032f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * 0.13f, u * 0.11f), 0f),
            )
        }
    }
    // 点位：行营（圆圈）、大本营（方框）、普通兵站（小点）
    for (i in 0 until spec.count) {
        val cx = px(i)
        val cy = py(i)
        when {
            spec.camp[i] -> {
                drawCircle(Color(0xFFFFFBEC).copy(alpha = 0.55f), u * 0.40f, Offset(cx, cy))
                drawCircle(Color(0xFF4B4A32).copy(alpha = 0.75f), u * 0.40f, Offset(cx, cy), style = Stroke(width = u * 0.045f))
            }
            spec.hq[i] -> {
                val s = u * 0.72f
                drawRoundRect(Color(0xFFFFFBEC).copy(alpha = 0.45f), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(u * 0.12f, u * 0.12f))
                drawRoundRect(Color(0xFF4B4A32).copy(alpha = 0.75f), Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(u * 0.12f, u * 0.12f), style = Stroke(width = u * 0.045f))
            }
            else -> drawCircle(Color(0xFF4B4A32).copy(alpha = 0.45f), u * 0.06f, Offset(cx, cy))
        }
    }
}

private fun DrawScope.drawJunqiMarks(state: JunqiState, g: JunqiGeom, selectedFrom: Int, targets: IntArray, lastFrom: Int, lastTo: Int) {
    val spec = state.spec
    val u = g.unit
    fun cx(i: Int) = g.ox + spec.x[i] * u
    fun cy(i: Int) = g.oy + spec.y[i] * u
    // 上一步落点
    if (lastFrom >= 0) drawCircle(Color(0xFFD9952B).copy(alpha = 0.8f), u * 0.50f, Offset(cx(lastFrom), cy(lastFrom)), style = Stroke(u * 0.045f))
    if (lastTo >= 0) drawCircle(Color(0xFFD9952B).copy(alpha = 0.9f), u * 0.50f, Offset(cx(lastTo), cy(lastTo)), style = Stroke(u * 0.05f))
    // 可落点
    for (t in targets) {
        if (state.pieceIdAt[t] < 0) {
            drawCircle(Color(0xFFB8452F).copy(alpha = 0.75f), u * 0.14f, Offset(cx(t), cy(t)))
        } else {
            drawCircle(Color(0xFFB8452F).copy(alpha = 0.85f), u * 0.50f, Offset(cx(t), cy(t)), style = Stroke(u * 0.06f))
        }
    }
    // 选中
    if (selectedFrom >= 0) {
        drawCircle(Color(0xFFD9952B), u * 0.56f, Offset(cx(selectedFrom), cy(selectedFrom)), style = Stroke(u * 0.055f))
    }
}

private fun DrawScope.drawJunqiPieces(state: JunqiState, g: JunqiGeom, text: NativeText, viewerSeat: Int, selectedFrom: Int) {
    val spec = state.spec
    val u = g.unit
    val token = u * 0.80f
    val fontPx = token * 0.58f
    for (p in 0 until spec.count) {
        val pid = state.pieceIdAt[p]
        if (pid < 0) continue
        val owner = state.pOwner[pid]
        val visible = state.isVisibleTo(viewerSeat, pid)
        val cx = g.ox + spec.x[p] * u
        val cy = g.oy + spec.y[p] * u
        val tl = Offset(cx - token / 2f, cy - token / 2f)
        val sz = Size(token, token)
        val cr = CornerRadius(token * 0.20f, token * 0.20f)
        // 阴影
        drawRoundRect(Color(0x40000000), tl + Offset(u * 0.03f, u * 0.05f), sz, cr)
        if (visible) {
            val color = seatColor(owner)
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFAEE), Color(0xFFEFDFC0))), tl, sz, cr)
            drawRoundRect(color, tl, sz, cr, style = Stroke(width = u * 0.045f))
            text.draw(
                drawContext.canvas.nativeCanvas,
                JunqiType.CHARS[state.pType[pid]],
                cx, cy, fontPx,
                android.graphics.Color.argb(255, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()),
            )
        } else {
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFF48586A), Color(0xFF2C3742))), tl, sz, cr)
            drawRoundRect(Color(0xFF8FA6B8).copy(alpha = 0.85f), tl, sz, cr, style = Stroke(width = u * 0.04f))
            text.draw(
                drawContext.canvas.nativeCanvas, "★", cx, cy, token * 0.42f,
                android.graphics.Color.argb(200, 190, 210, 225),
            )
        }
    }
}