package com.loomy.yiqu.ui.common

import com.loomy.yiqu.i18n.I18n

import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.ui.theme.Palette

/** 在 Canvas 上绘制中文文字的轻量工具（使用原生 Canvas + Paint，避免额外测量开销）。 */
class NativeText {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val serif = Typeface.create("serif", Typeface.NORMAL)
    private val serifBold = Typeface.create("serif", Typeface.BOLD)
    private val sans = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold = Typeface.create("sans-serif", Typeface.BOLD)

    private val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeJoin = android.graphics.Paint.Join.ROUND
    }

    /** 描边 + 填充文字（用于国际象棋棋子：浅色棋子用描边凸显轮廓）。 */
    fun drawOutlined(
        canvas: android.graphics.Canvas,
        text: String,
        cx: Float,
        cy: Float,
        sizePx: Float,
        fillColor: Int,
        strokeColor: Int,
        strokeWidth: Float = sizePx * 0.045f,
        bold: Boolean = false,
        serifFont: Boolean = true,
        symbolsFont: Boolean = false,
    ) {
        val tf = if (symbolsFont) Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL) else if (serifFont) (if (bold) serifBold else serif) else (if (bold) sansBold else sans)
        paint.typeface = tf
        paint.textSize = sizePx
        paint.textAlign = android.graphics.Paint.Align.CENTER
        val fm = paint.fontMetrics
        val y = cy - (fm.ascent + fm.descent) / 2f
        strokePaint.typeface = tf
        strokePaint.textSize = sizePx
        strokePaint.textAlign = android.graphics.Paint.Align.CENTER
        strokePaint.color = strokeColor
        strokePaint.strokeWidth = strokeWidth
        val shown = I18n.tr(text)
        canvas.drawText(shown, cx, y, strokePaint)
        paint.color = fillColor
        canvas.drawText(shown, cx, y, paint)
    }

    fun draw(
        canvas: android.graphics.Canvas,
        text: String,
        cx: Float,
        cy: Float,
        sizePx: Float,
        color: Int,
        bold: Boolean = true,
        serifFont: Boolean = true,
        symbolsFont: Boolean = false,
    ) {
        paint.typeface = when {
            symbolsFont -> Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            serifFont && bold -> serifBold
            serifFont -> serif
            bold -> sansBold
            else -> sans
        }
        paint.textSize = sizePx
        paint.color = color
        paint.textAlign = android.graphics.Paint.Align.CENTER
        val fm = paint.fontMetrics
        canvas.drawText(I18n.tr(text), cx, cy - (fm.ascent + fm.descent) / 2f, paint)
    }
}

val LEVEL_NAMES = listOf("入门", "初级", "中级", "高级", "大师")
val LEVEL_EMOJI = listOf("🌱", "🙂", "🧠", "🔥", "👑")
private val EN_LEVEL_SHORT = listOf("Novice", "Easy", "Mid", "Hard", "Master")

fun levelName(level: Int): String = LEVEL_NAMES[(level - 1).coerceIn(0, 4)]
fun levelEmoji(level: Int): String = LEVEL_EMOJI[(level - 1).coerceIn(0, 4)]
/** 带表情的难度标签，如 “🔥 高级”。 */
fun levelLabel(level: Int): String = levelEmoji(level) + " " + levelName(level)

/** 圆角胶囊按钮（用于模式选择、难度选择等）。 */
@Composable
fun SelectPill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val scale by animateFloatAsState(if (selected) 1.0f else 0.97f, label = "pillScale")
    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) accent else Palette.Card)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else Color(0xFFE2DDEF),
                shape = RoundedCornerShape(20.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else Palette.Ink,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (selected) Color.White.copy(alpha = 0.85f) else Palette.InkFaint,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** 一排等宽的选项胶囊。 */
@Composable
fun PillRow(
    items: List<String>,
    selectedIndex: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitles: List<String>? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { i, s ->
            SelectPill(
                text = s,
                selected = i == selectedIndex,
                accent = accent,
                onClick = { onSelect(i) },
                modifier = Modifier.weight(1f),
                subtitle = subtitles?.getOrNull(i),
            )
        }
    }
}

/** 5 档难度选择（带表情的小胶囊）。 */
@Composable
fun DifficultyRow(
    level: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        LEVEL_NAMES.forEachIndexed { i, name ->
            val selected = (i + 1) == level
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) accent else Palette.Card)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent else Color(0xFFE2DDEF),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .clickable { onSelect(i + 1) }
                    .padding(vertical = if (wide) 11.dp else 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(LEVEL_EMOJI[i], fontSize = if (wide) 15.sp else 12.sp, lineHeight = 16.sp)
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (I18n.english) EN_LEVEL_SHORT[i] else name,
                        fontSize = if (wide) 15.sp else if (I18n.english) 10.5.sp else 12.5.sp,
                        color = if (selected) Color.White else Palette.Ink,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** 主按钮（开始对局）。 */
@Composable
fun PrimaryActionButton(
    text: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    wide: Boolean = false,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (wide) 64.dp else 56.dp)
            .shadow(10.dp, shape, clip = false, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    if (enabled) listOf(accent.copy(alpha = 0.88f), accent, accent.copy(alpha = 0.9f)) else listOf(Color(0xFFBEB6A6), Color(0xFFAFA694))
                )
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = if (wide) 20.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp,
        )
    }
}

/** 次要的大按钮：局域网联机入口。 */
@Composable
fun LanActionButton(
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "局域网双人联机",
    wide: Boolean = false,
) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (wide) 56.dp else 48.dp)
            .clip(shape)
            .background(Palette.Card)
            .border(1.5.dp, accent.copy(alpha = 0.55f), shape)
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📶", fontSize = if (wide) 18.sp else 15.sp)
        Spacer(Modifier.width(7.dp))
        Text(text, color = accent, fontSize = if (wide) 16.5.sp else 14.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/** 小号胶囊按钮（游戏界面的操作栏）。 */
@Composable
fun SmallActionButton(
    text: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (filled) { if (enabled) accent else accent.copy(alpha = 0.32f) } else Palette.Card)
            .border(1.5.dp, if (enabled) accent.copy(alpha = if (filled) 1f else 0.5f) else Color(0xFFDDD8EA), shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = if (isTabletScreen()) 18.dp else 14.dp, vertical = if (isTabletScreen()) 12.dp else 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = if (isTabletScreen()) 15.5.sp else 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> Palette.InkFaint
                filled -> Color.White
                else -> accent
            },
            maxLines = 1,
        )
    }
}

/** 游戏界面顶栏。 */
@Composable
fun GameTopBar(
    title: String,
    subtitle: String,
    accent: Color,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Palette.Card)
                .border(1.dp, Color(0xFFDDD2BF), CircleShape)
                .clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            Text("←", fontSize = 19.sp, color = Palette.Ink, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = Palette.Ink,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = accent,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        if (trailing != null) trailing()
    }
}

/** 小节标题。 */
@Composable
fun SectionLabel(text: String, accent: Color, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = Palette.InkSoft,
            letterSpacing = 1.sp,
        )
    }
}

/** 对局结束时的结果浮层。 */
@Composable
fun ResultOverlay(
    visible: Boolean,
    title: String,
    message: String,
    accent: Color,
    onRestart: () -> Unit,
    onHome: () -> Unit,
    restartText: String = "再来一局",
) {
    if (!visible) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Palette.Card)
            .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = accent,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                fontSize = 13.sp,
                color = Palette.InkSoft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallActionButton(text = "返回首页", accent = Palette.InkSoft, onClick = onHome, modifier = Modifier.weight(1f))
                SmallActionButton(text = restartText, accent = accent, onClick = onRestart, modifier = Modifier.weight(1f), filled = true)
            }
        }
    }
}

/** 与屏幕宽度成比例的小圆点指示器。 */
@Composable
fun DotIndicator(count: Int, current: Int, accent: Color, modifier: Modifier = Modifier, dotSize: Dp = 7.dp) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(
                modifier = Modifier
                    .size(if (i == current) dotSize + 5.dp else dotSize, dotSize)
                    .clip(RoundedCornerShape(50))
                    .background(if (i == current) accent else accent.copy(alpha = 0.28f)),
            )
        }
    }
}

/** 纯色画笔，便于在 Canvas 上画线。 */
fun solid(color: Color) = SolidColor(color)