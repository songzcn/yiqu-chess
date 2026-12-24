package com.loomy.yiqu.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.ui.theme.Palette

/**
 * 横屏对局界面的统一骨架：左侧棋盘区（自适应大小），右侧信息面板。
 * 右侧面板可以收起 / 展开：收起后棋盘自动放大到近乎全屏，只留下一列小按钮（展开、返回）。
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
        val panelW = (maxWidth * 0.34f).coerceIn(232.dp, 330.dp)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = if (panelOpen) 8.dp else 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                board(Modifier.fillMaxSize())
            }

            AnimatedVisibility(
                visible = panelOpen,
                enter = slideInHorizontally(tween(240)) { it / 2 } + fadeIn(tween(200)),
                exit = slideOutHorizontally(tween(200)) { it / 2 } + fadeOut(tween(160)),
            ) {
                Column(modifier = Modifier.width(panelW).fillMaxHeight()) {
                    // 顶栏：返回 + 标题 + 声音开关 + 收起面板
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundIconButton(glyph = "←", contentDescription = "返回", accent = Palette.Ink) { onBack() }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                color = Palette.Ink,
                                maxLines = 1,
                            )
                            Text(
                                text = subtitle,
                                fontSize = 11.sp,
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
                    Spacer(Modifier.height(5.dp))
                    status()
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Palette.Card.copy(alpha = 0.86f))
                            .border(1.5.dp, accent.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                    ) {
                        info()
                    }
                    Spacer(Modifier.height(8.dp))
                    actions()
                }
            }

            if (!panelOpen) {
                // 收起后的小竖条：展开 + 返回
                Column(
                    modifier = Modifier
                        .width(46.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Palette.Card.copy(alpha = 0.9f))
                        .border(1.5.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RoundIconButton(glyph = "‹", contentDescription = "展开面板", accent = accent) { panelOpen = true }
                    Spacer(Modifier.height(6.dp))
                    RoundIconButton(glyph = "←", contentDescription = "返回", accent = Palette.Ink) { onBack() }
                    Spacer(Modifier.weight(1f))
                    SoundToggle(accent)
                }
            }
        }
        overlay()
    }
}

/** 小圆按钮。 */
@Composable
fun RoundIconButton(glyph: String, contentDescription: String, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape)
            .clickable(onClickLabel = contentDescription) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = 17.sp, color = accent, fontWeight = FontWeight.Bold, lineHeight = 18.sp)
    }
}

/** 音效开关：点击切换（同时带一下轻触感）。 */
@Composable
fun SoundToggle(accent: Color) {
    val haptic = LocalHapticFeedback.current
    val on = Juice.soundOn
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = if (on) 0.12f else 0.05f))
            .clickable(onClickLabel = "音效开关") {
                Juice.soundOn = !Juice.soundOn
                if (Juice.soundOn) Juice.place() else runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(if (on) "🔊" else "🔇", fontSize = 15.sp, lineHeight = 16.sp)
    }
}

/** 状态条：圆点 + 文字 + 可选的提示（如“将军！”）。 */
@Composable
fun StatusLine(dotColor: Color, text: String, accentText: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Palette.Ink, maxLines = 1)
        if (!accentText.isNullOrEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = accentText,
                fontSize = 13.5.sp,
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
        Box(Modifier.padding(horizontal = 30.dp)) { content() }
    }
}