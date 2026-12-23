package com.loomy.yiqu.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.ui.theme.Palette

/**
 * 横屏对局界面的统一骨架：左侧棋盘区（自适应大小），右侧信息面板
 * （顶栏 + 状态条 + 可滚动的信息区 + 固定底部操作栏）。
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
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .systemBarsPadding(),
    ) {
        val panelW = (maxWidth * 0.35f).coerceIn(248.dp, 340.dp)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                board(Modifier.fillMaxSize())
            }
            Column(modifier = Modifier.width(panelW).fillMaxHeight()) {
                // 顶栏：返回 + 标题 + 副标题
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Palette.Card)
                            .border(1.dp, Color(0xFFDDD2BF), CircleShape)
                            .clickable { onBack() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("←", fontSize = 18.sp, color = Palette.Ink, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = Palette.Ink,
                            maxLines = 1,
                        )
                        Text(
                            text = subtitle,
                            fontSize = 11.5.sp,
                            color = accent,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (trailing != null) trailing()
                }
                Spacer(Modifier.height(5.dp))
                status()
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Palette.Card.copy(alpha = 0.82f))
                        .border(1.dp, accent.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                ) {
                    info()
                }
                Spacer(Modifier.height(8.dp))
                actions()
            }
        }
        overlay()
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
        Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink, maxLines = 1)
        if (!accentText.isNullOrEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = accentText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFD0342C),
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