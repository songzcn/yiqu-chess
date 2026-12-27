package com.loomy.yiqu.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.ui.theme.Palette

/** 是否为平板 / 大屏（一加平板 2 Pro 等，最小边 ≥ 600dp）。 */
@Composable
fun isTabletScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600

/**
 * 对局界面统一骨架：棋盘区 + 可收起/展开的信息面板。
 * - 手机：固定横屏，左右布局（棋盘 | 右侧面板）；
 * - 平板横屏：左右布局，棋盘与面板均按大屏放大；
 * - 平板竖屏：上下布局（棋盘在上、横向面板在下），棋盘能占满宽度，收起后近乎全屏。
 */
@Composable
fun GameFrame(
    title: String,
    subtitle: String,
    accent: Color,
    onBack: () -> Unit,
    background: Brush,
    status: @Composable () -> Unit,
    board: @Composable (Modifier) -> Unit,
    info: @Composable ColumnScope.() -> Unit,
    actions: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    overlay: @Composable () -> Unit = {},
    defaultPanelOpen: Boolean = true,
) {
    var panelOpen by rememberSaveable { mutableStateOf(defaultPanelOpen) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .systemBarsPadding(),
    ) {
        val expanded = maxWidth >= 840.dp
        val stacked = expanded && maxHeight > maxWidth // 平板竖屏：上下布局
        val pad = if (expanded) 14.dp else 6.dp
        val vPad = if (expanded) 8.dp else 2.dp   // 手机上尽量少留边，把高度都让给棋盘
        val totalHeight = maxHeight

        if (stacked) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = pad, end = pad, top = 4.dp, bottom = pad),
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = if (panelOpen) 10.dp else 4.dp),
                    contentAlignment = Alignment.Center,
                ) { board(Modifier.fillMaxSize()) }

                AnimatedVisibility(
                    visible = panelOpen,
                    enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((totalHeight * 0.27f).coerceIn(250.dp, 340.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(Palette.Card.copy(alpha = 0.92f))
                            .border(1.5.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoundIconButton(glyph = "←", contentDescription = "返回", accent = Palette.Ink) { onBack() }
                            Spacer(Modifier.width(10.dp))
                            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Palette.Ink, maxLines = 1)
                            Spacer(Modifier.width(10.dp))
                            Text(subtitle, fontSize = 13.sp, color = accent, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.weight(1f))
                            if (trailing != null) trailing()
                            SoundToggle(accent)
                            Spacer(Modifier.width(6.dp))
                            RoundIconButton(glyph = "⌄", contentDescription = "收起面板", accent = accent) { panelOpen = false }
                        }
                        Spacer(Modifier.height(6.dp))
                        status()
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Palette.Paper.copy(alpha = 0.6f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) { info() }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.width(260.dp).fillMaxHeight()) { actions() }
                        }
                    }
                }

                if (!panelOpen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Palette.Card.copy(alpha = 0.92f))
                            .border(1.5.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoundIconButton(glyph = "⌃", contentDescription = "展开面板", accent = accent) { panelOpen = true }
                        Spacer(Modifier.width(10.dp))
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Palette.Ink)
                        Spacer(Modifier.weight(1f))
                        RoundIconButton(glyph = "←", contentDescription = "返回", accent = Palette.Ink) { onBack() }
                        SoundToggle(accent)
                    }
                }
            }
        } else {
            val panelW = if (expanded) (maxWidth * 0.28f).coerceIn(280.dp, 420.dp)
            else (maxWidth * 0.31f).coerceIn(214.dp, 330.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = pad, end = pad, top = vPad, bottom = vPad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = if (panelOpen) (if (expanded) 10.dp else 6.dp) else 2.dp),
                    contentAlignment = Alignment.Center,
                ) { board(Modifier.fillMaxSize()) }

                AnimatedVisibility(
                    visible = panelOpen,
                    enter = slideInHorizontally(tween(240)) { it / 2 } + fadeIn(tween(200)),
                    exit = slideOutHorizontally(tween(200)) { it / 2 } + fadeOut(tween(160)),
                ) {
                    Column(modifier = Modifier.width(panelW).fillMaxHeight()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoundIconButton(glyph = "←", contentDescription = "返回", accent = Palette.Ink) { onBack() }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = if (expanded) 21.sp else 18.sp,
                                    color = Palette.Ink,
                                    maxLines = 1,
                                )
                                Text(
                                    text = subtitle,
                                    fontSize = if (expanded) 12.5.sp else 11.sp,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (trailing != null) trailing()
                            SoundToggle(accent)
                            Spacer(Modifier.width(4.dp))
                            RoundIconButton(glyph = "›", contentDescription = "收起面板", accent = accent) { panelOpen = false }
                        }
                        Spacer(Modifier.height(6.dp))
                        status()
                        Spacer(Modifier.height(6.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Palette.Card.copy(alpha = 0.86f))
                                .border(1.5.dp, accent.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                                .padding(horizontal = if (expanded) 14.dp else 11.dp, vertical = 10.dp),
                        ) { info() }
                        Spacer(Modifier.height(8.dp))
                        actions()
                    }
                }

                if (!panelOpen) {
                    val railW = if (expanded) 54.dp else 42.dp
                    Column(
                        modifier = Modifier
                            .width(railW)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Palette.Card.copy(alpha = 0.92f))
                            .border(1.5.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                            .padding(vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RoundIconButton(glyph = "‹", contentDescription = "展开面板", accent = accent) { panelOpen = true }
                        Spacer(Modifier.height(8.dp))
                        RoundIconButton(glyph = "←", contentDescription = "返回", accent = Palette.Ink) { onBack() }
                        Spacer(Modifier.weight(1f))
                        SoundToggle(accent)
                    }
                }
            }
        }
        overlay()
    }
}

/** 小圆按钮（平板上自动加大到 42dp，更好点按）。 */
@Composable
fun RoundIconButton(glyph: String, contentDescription: String, accent: Color, onClick: () -> Unit) {
    val tablet = isTabletScreen()
    Box(
        modifier = Modifier
            .size(if (tablet) 42.dp else 34.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape)
            .clickable(onClickLabel = contentDescription) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = if (tablet) 20.sp else 17.sp, color = accent, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
    }
}

/** 音效开关：点击切换（同时带一下轻触感）。 */
@Composable
fun SoundToggle(accent: Color) {
    val haptic = LocalHapticFeedback.current
    val tablet = isTabletScreen()
    val on = Juice.soundOn
    Box(
        modifier = Modifier
            .size(if (tablet) 42.dp else 34.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = if (on) 0.12f else 0.05f))
            .clickable(onClickLabel = "音效开关") {
                Juice.soundOn = !Juice.soundOn
                if (Juice.soundOn) Juice.place() else runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(if (on) "🔊" else "🔇", fontSize = if (tablet) 18.sp else 15.sp, lineHeight = 18.sp)
    }
}

/** 状态条：圆点 + 文字 + 可选的提示（如“将军！”）。 */
@Composable
fun StatusLine(dotColor: Color, text: String, accentText: String? = null) {
    val tablet = isTabletScreen()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (tablet) 12.dp else 10.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = if (tablet) 15.sp else 13.5.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, maxLines = 1)
        if (!accentText.isNullOrEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = accentText,
                fontSize = if (tablet) 15.sp else 13.5.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFE5322A),
                maxLines = 1,
            )
        }
    }
}

/** 结果浮层的半透明遮罩容器。 */
@Composable
fun OverlayScrim(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.padding(horizontal = 24.dp).widthIn(max = 460.dp)) { content() }
    }
}
