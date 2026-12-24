package com.loomy.yiqu.ui.battleship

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
import com.loomy.yiqu.game.battleship.BattleFleet
import com.loomy.yiqu.game.battleship.BsRules
import com.loomy.yiqu.ui.common.NativeText

private class BsGeom(val w: Float, val h: Float) {
    val cell: Float = minOf(w / 10.95f, h / 10.95f)
    val size: Float = cell * 10f
    val ox: Float = (w - size) / 2f
    val oy: Float = (h - size) / 2f
}

/**
 * 10×10 海域网格。
 * @param markers 射击记录（0 未知 / 1 未中 / 2 命中 / 3 已沉格）
 * @param fleet 需要显示的舰队（我方海域显示自己的舰船；敌方海域传 null）
 */
@Composable
fun BattleshipGrid(
    markers: IntArray,
    fleet: BattleFleet?,
    enabled: Boolean,
    highlight: Int,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val g = BsGeom(size.width.toFloat(), size.height.toFloat())
                        val c = ((pos.x - g.ox) / g.cell).toInt()
                        val r = ((pos.y - g.oy) / g.cell).toInt()
                        if (r in 0..9 && c in 0..9) onTap(r * 10 + c)
                    }
                },
        ) {
            val g = BsGeom(size.width, size.height)
            drawBsGrid(g, text, markers, fleet, highlight)
        }
    }
}

private fun DrawScope.drawBsGrid(g: BsGeom, text: NativeText, markers: IntArray, fleet: BattleFleet?, highlight: Int) {
    val pad = g.cell * 0.36f
    val left = g.ox - pad
    val top = g.oy - pad
    val bw = g.size + pad * 2
    val bh = g.size + pad * 2
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFDCEAF4), Color(0xFFC3D9E8), Color(0xFFB2CCDE))),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(g.cell * 0.3f, g.cell * 0.3f),
    )
    drawRoundRect(
        color = Color(0xFF4A6A80).copy(alpha = 0.6f),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(g.cell * 0.3f, g.cell * 0.3f),
        style = Stroke(g.cell * 0.05f),
    )
    // 坐标
    val labelColor = android.graphics.Color.argb(150, 50, 74, 92)
    for (c in 0..9) text.draw(drawContext.canvas.nativeCanvas, ('A' + c).toString(), g.ox + c * g.cell + g.cell / 2f, g.oy - pad * 0.60f, g.cell * 0.30f, labelColor, bold = false, serifFont = false)
    for (r in 0..9) text.draw(drawContext.canvas.nativeCanvas, (r + 1).toString(), g.ox - pad * 0.60f, g.oy + r * g.cell + g.cell / 2f, g.cell * 0.30f, labelColor, bold = false, serifFont = false)

    // 网格
    val line = Color(0xFF4A6A80).copy(alpha = 0.35f)
    for (i in 0..10) {
        drawLine(line, Offset(g.ox + i * g.cell, g.oy), Offset(g.ox + i * g.cell, g.oy + g.size), g.cell * 0.03f)
        drawLine(line, Offset(g.ox, g.oy + i * g.cell), Offset(g.ox + g.size, g.oy + i * g.cell), g.cell * 0.03f)
    }
    // 舰船（仅我方网格）
    if (fleet != null) {
        for ((idx, ship) in fleet.ships.withIndex()) {
            val shade = Color(0xFF7C97AD).copy(alpha = 0.92f - idx * 0.06f)
            for (c in ship.cells) {
                val r = c / 10
                val col = c % 10
                val x0 = g.ox + col * g.cell
                val y0 = g.oy + r * g.cell
                drawRoundRect(
                    color = shade,
                    topLeft = Offset(x0 + g.cell * 0.10f, y0 + g.cell * 0.10f),
                    size = Size(g.cell * 0.80f, g.cell * 0.80f),
                    cornerRadius = CornerRadius(g.cell * 0.16f, g.cell * 0.16f),
                )
            }
        }
    }
    // 射击标记
    for (i in 0 until BsRules.N) {
        val m = markers[i]
        if (m == 0) continue
        val r = i / 10
        val c = i % 10
        val cx = g.ox + (c + 0.5f) * g.cell
        val cy = g.oy + (r + 0.5f) * g.cell
        when (m) {
            BsRules.MISS -> {
                drawCircle(Color(0xFF3A5A70).copy(alpha = 0.65f), g.cell * 0.10f, Offset(cx, cy))
                drawCircle(Color(0xFF3A5A70).copy(alpha = 0.45f), g.cell * 0.10f, Offset(cx, cy), style = Stroke(g.cell * 0.03f))
            }
            BsRules.HIT -> {
                drawCircle(Color(0xFFE07B2E), g.cell * 0.24f, Offset(cx, cy))
                drawCircle(Color(0xFF8E3B12), g.cell * 0.24f, Offset(cx, cy), style = Stroke(g.cell * 0.05f))
            }
            BsRules.SUNK -> {
                drawRoundRect(
                    color = Color(0xFFB03A2E).copy(alpha = 0.8f),
                    topLeft = Offset(g.ox + c * g.cell + g.cell * 0.08f, g.oy + r * g.cell + g.cell * 0.08f),
                    size = Size(g.cell * 0.84f, g.cell * 0.84f),
                    cornerRadius = CornerRadius(g.cell * 0.14f, g.cell * 0.14f),
                )
                drawLine(Color(0xFFFFFFFF).copy(alpha = 0.75f), Offset(cx - g.cell * 0.16f, cy - g.cell * 0.16f), Offset(cx + g.cell * 0.16f, cy + g.cell * 0.16f), g.cell * 0.06f)
                drawLine(Color(0xFFFFFFFF).copy(alpha = 0.75f), Offset(cx + g.cell * 0.16f, cy - g.cell * 0.16f), Offset(cx - g.cell * 0.16f, cy + g.cell * 0.16f), g.cell * 0.06f)
            }
        }
    }
    // 最新落点
    if (highlight >= 0) {
        val r = highlight / 10
        val c = highlight % 10
        drawRoundRect(
            color = Color(0xFFD9952B),
            topLeft = Offset(g.ox + c * g.cell + g.cell * 0.04f, g.oy + r * g.cell + g.cell * 0.04f),
            size = Size(g.cell * 0.92f, g.cell * 0.92f),
            cornerRadius = CornerRadius(g.cell * 0.12f, g.cell * 0.12f),
            style = Stroke(g.cell * 0.06f),
        )
    }
}