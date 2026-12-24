package com.loomy.yiqu.ui.go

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
import com.loomy.yiqu.ui.common.NativeText
import kotlin.math.min

class GoBoardGeometry(val w: Float, val h: Float, val size: Int) {
    val cell: Float = min(w / (size + 0.86f), h / (size + 0.86f))
    val ox: Float = (w - (size - 1) * cell) / 2f
    val oy: Float = (h - (size - 1) * cell) / 2f
    fun x(idx: Int): Float = ox + (idx % size) * cell
    fun y(idx: Int): Float = oy + (idx / size) * cell
}

@Composable
fun GoBoardView(
    cells: ByteArray,
    boardSize: Int,
    ko: Int,
    lastMove: Int,
    territory: ByteArray?,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boardSize, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val g = GoBoardGeometry(size.width.toFloat(), size.height.toFloat(), boardSize)
                        val c = Math.round((pos.x - g.ox) / g.cell)
                        val r = Math.round((pos.y - g.oy) / g.cell)
                        if (r in 0 until boardSize && c in 0 until boardSize) {
                            val dx = pos.x - g.x(r * boardSize + c)
                            val dy = pos.y - g.y(r * boardSize + c)
                            val limit = g.cell * 0.60f
                            if (dx * dx + dy * dy <= limit * limit) onTap(r * boardSize + c)
                        }
                    }
                },
        ) {
            val g = GoBoardGeometry(size.width, size.height, boardSize)
            drawGoBoardBackground(g)
            // 地盘标记（终局时）
            if (territory != null) {
                for (i in 0 until boardSize * boardSize) {
                    if (cells[i].toInt() != 0) continue
                    val t = territory[i].toInt()
                    if (t == 0) continue
                    val half = g.cell * 0.17f
                    val cx = g.x(i)
                    val cy = g.y(i)
                    if (t == 1) {
                        drawRect(
                            color = Color(0xB31E1A16),
                            topLeft = Offset(cx - half, cy - half),
                            size = Size(half * 2, half * 2),
                        )
                    } else {
                        drawRect(
                            color = Color(0xE6F7F3E8),
                            topLeft = Offset(cx - half, cy - half),
                            size = Size(half * 2, half * 2),
                        )
                        drawRect(
                            color = Color(0x88554C3B),
                            topLeft = Offset(cx - half, cy - half),
                            size = Size(half * 2, half * 2),
                            style = Stroke(width = g.cell * 0.025f),
                        )
                    }
                }
            }
            // 棋子
            for (i in 0 until boardSize * boardSize) {
                val v = cells[i].toInt()
                if (v == 0) continue
                drawGoStone(g.x(i), g.y(i), g.cell * 0.46f, v == 1)
            }
            // 最后一手
            if (lastMove >= 0 && cells[lastMove].toInt() != 0) {
                val cx = g.x(lastMove)
                val cy = g.y(lastMove)
                val black = cells[lastMove].toInt() == 1
                drawCircle(
                    color = if (black) Color(0xFFF2E9D8) else Color(0xFF23201C),
                    radius = g.cell * 0.13f,
                    center = Offset(cx, cy),
                )
            }
            // 劫点提示
            if (ko >= 0 && cells[ko].toInt() == 0) {
                drawCircle(
                    color = Color(0xFFB8452F).copy(alpha = 0.8f),
                    radius = g.cell * 0.16f,
                    center = Offset(g.x(ko), g.y(ko)),
                    style = Stroke(width = g.cell * 0.05f),
                )
            }
            // 坐标标记
            val labelColor = android.graphics.Color.argb(120, 60, 42, 24)
            for (i in 0 until boardSize) {
                val letter = ('A' + i + (if (i >= 8) 1 else 0)).toString() // 跳过 I
                text.draw(drawContext.canvas.nativeCanvas, letter, g.ox + i * g.cell, g.oy - g.cell * 0.62f, g.cell * 0.34f, labelColor, bold = false, serifFont = false)
                text.draw(drawContext.canvas.nativeCanvas, (boardSize - i).toString(), g.ox - g.cell * 0.62f, g.oy + i * g.cell, g.cell * 0.34f, labelColor, bold = false, serifFont = false)
            }
        }
    }
}

private fun DrawScope.drawGoBoardBackground(g: GoBoardGeometry) {
    val pad = g.cell * 0.35f
    val corner = CornerRadius(g.cell * 0.28f, g.cell * 0.28f)
    val left = g.ox - pad
    val top = g.oy - pad
    val bw = (g.size - 1) * g.cell + pad * 2
    val bh = (g.size - 1) * g.cell + pad * 2
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFEACB98), Color(0xFFDDB779), Color(0xFFCFA56A))),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = corner,
    )
    // 木纹
    for (k in 0 until 9) {
        val yy = top + bh * (k + 0.5f) / 9f
        drawLine(
            color = Color(0xFF8E6A3F).copy(alpha = 0.08f),
            start = Offset(left + bw * 0.03f, yy),
            end = Offset(left + bw * 0.97f, yy + bh * 0.012f),
            strokeWidth = bh * 0.012f,
        )
    }
    drawRoundRect(
        color = Color(0xFF7C5A30).copy(alpha = 0.6f),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = corner,
        style = Stroke(width = g.cell * 0.045f),
    )
    val line = Color(0xFF3E2E1B).copy(alpha = 0.85f)
    val lw = g.cell * 0.032f
    for (i in 0 until g.size) {
        drawLine(line, Offset(g.ox, g.oy + i * g.cell), Offset(g.ox + (g.size - 1) * g.cell, g.oy + i * g.cell), lw)
        drawLine(line, Offset(g.ox + i * g.cell, g.oy), Offset(g.ox + i * g.cell, g.oy + (g.size - 1) * g.cell), lw)
    }
    // 星位
    val stars = when (g.size) {
        9 -> intArrayOf(2, 4, 6)
        13 -> intArrayOf(3, 6, 9)
        else -> intArrayOf(3, 9, 15)
    }
    for (r in stars) for (c in stars) {
        drawCircle(line, g.cell * 0.10f, Offset(g.ox + c * g.cell, g.oy + r * g.cell))
    }
}

private fun DrawScope.drawGoStone(cx: Float, cy: Float, radius: Float, black: Boolean) {
    drawCircle(Color(0x40000000), radius, Offset(cx + radius * 0.10f, cy + radius * 0.16f))
    if (black) {
        drawCircle(
            Brush.radialGradient(
                colors = listOf(Color(0xFF787878), Color(0xFF2A2A2A), Color(0xFF0B0B0B)),
                center = Offset(cx - radius * 0.35f, cy - radius * 0.40f),
                radius = radius * 1.85f,
            ),
            radius, Offset(cx, cy),
        )
        drawCircle(Color(0xFF050505), radius, Offset(cx, cy), style = Stroke(radius * 0.045f))
    } else {
        drawCircle(
            Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFF6F3EA), Color(0xFFCFC8B6)),
                center = Offset(cx - radius * 0.35f, cy - radius * 0.40f),
                radius = radius * 1.85f,
            ),
            radius, Offset(cx, cy),
        )
        drawCircle(Color(0xFF958E7D).copy(alpha = 0.75f), radius, Offset(cx, cy), style = Stroke(radius * 0.06f))
    }
}