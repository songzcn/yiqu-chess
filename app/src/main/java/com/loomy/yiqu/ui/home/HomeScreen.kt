package com.loomy.yiqu.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.ui.common.DifficultyRow
import com.loomy.yiqu.ui.common.DotIndicator
import com.loomy.yiqu.ui.common.PillRow
import com.loomy.yiqu.ui.common.PrimaryActionButton
import com.loomy.yiqu.ui.common.SectionLabel
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.launch

private val XQ_DESC = listOf(
    "只看一步棋，偶尔会走出漏着，适合刚熟悉规则时练手。",
    "能算到两步，看到白送的子会吃掉，但还算好对付。",
    "三步搜索，懂得子力交换和基本杀法，需要认真应对。",
    "五步以上的深算，善于抓住战术机会，别轻易露破绽。",
    "全力思考、步步紧逼，欢迎来挑战。",
)
private val GO_DESC = listOf(
    "随手落子、偶尔吃子，适合先熟悉落子与提子规则。",
    "会守角、会逃跑，懂得吃子与连络。",
    "会计算局部对杀，也会抢占大场。",
    "会评估厚薄与模样，注重全局平衡。",
    "深算局部变化，善于经营大势。",
)
private val JQ_DESC = listOf(
    "行棋随意，常把大子送到你面前。",
    "懂得吃子与躲避，偶尔会判断失误。",
    "会试探暗子、护旗守雷，有来有回。",
    "懂得配合作战、围点打援，攻守有度。",
    "算路精准、步步为营，四国局里也很有压迫感。",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onStartXiangqi: (Int) -> Unit,
    onStartGo: (size: Int, level: Int, playerBlack: Boolean) -> Unit,
    onStartJunqi: (fourPlayer: Boolean, hidden: Boolean, level: Int) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()

    // 各棋类的选择状态
    var xqLevel by rememberSaveable { mutableIntStateOf(2) }
    var goSizeIdx by rememberSaveable { mutableIntStateOf(0) }
    var goLevel by rememberSaveable { mutableIntStateOf(2) }
    var goBlack by rememberSaveable { mutableStateOf(true) }
    var jqFour by rememberSaveable { mutableStateOf(false) }
    var jqHidden by rememberSaveable { mutableStateOf(true) }
    var jqLevel by rememberSaveable { mutableIntStateOf(2) }

    val accents = listOf(Palette.Vermilion, Palette.Jade, Palette.Olive)
    val current = pagerState.currentPage

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFF9F3E6), Color(0xFFF2E8D4), Color(0xFFEDDFC5)))),
    ) {
        Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
            // 品牌头
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Palette.Vermilion, Palette.VermilionDark))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("弈", color = Color(0xFFFFF3DC), fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "弈趣",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = Palette.Ink,
                    )
                    Text("离线棋社 · 人机对弈", fontSize = 11.5.sp, color = Palette.InkSoft, letterSpacing = 1.sp)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.Card.copy(alpha = 0.7f))
                        .border(1.dp, Color(0xFFDDD2BF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text("无需联网", fontSize = 11.sp, color = Palette.InkSoft, fontWeight = FontWeight.Medium)
                }
            }

            // 顶部标签（与滑动联动）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFFEADFC9))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val tabs = listOf("中国象棋", "围棋", "军棋")
                tabs.forEachIndexed { i, name ->
                    val selected = current == i
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) accents[i] else Color.Transparent)
                            .clickable { scope.launch { pagerState.animateScrollToPage(i) } }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = name,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else Palette.InkSoft,
                        )
                    }
                }
            }

            // 左右滑动的页面
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                pageSpacing = 0.dp,
            ) { page ->
                when (page) {
                    0 -> XiangqiPage(
                        level = xqLevel,
                        onLevel = { xqLevel = it },
                        onStart = { onStartXiangqi(xqLevel) },
                        accent = Palette.Vermilion,
                    )
                    1 -> GoPage(
                        sizeIdx = goSizeIdx,
                        onSize = { goSizeIdx = it },
                        level = goLevel,
                        onLevel = { goLevel = it },
                        playerBlack = goBlack,
                        onPlayerBlack = { goBlack = it },
                        onStart = { onStartGo(listOf(9, 13, 19)[goSizeIdx], goLevel, goBlack) },
                        accent = Palette.Jade,
                    )
                    else -> JunqiPage(
                        four = jqFour,
                        onFour = { jqFour = it },
                        hidden = jqHidden,
                        onHidden = { jqHidden = it },
                        level = jqLevel,
                        onLevel = { jqLevel = it },
                        onStart = { onStartJunqi(jqFour, jqHidden, jqLevel) },
                        accent = Palette.Olive,
                    )
                }
            }

            // 底部：页面指示 + 滑动提示
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp, top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DotIndicator(count = 3, current = current, accent = accents[current])
                Spacer(Modifier.height(4.dp))
                Text("← 左右滑动，切换棋类 →", fontSize = 11.sp, color = Palette.InkFaint, letterSpacing = 1.sp)
            }
        }
    }
}

@Composable
private fun PageHeader(cn: String, en: String, tagline: String, accent: Color) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(cn, style = MaterialTheme.typography.headlineLarge, color = Palette.Ink)
        Spacer(Modifier.width(10.dp))
        Text(
            en,
            fontSize = 11.sp,
            color = accent.copy(alpha = 0.8f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
    Spacer(Modifier.height(2.dp))
    Text(tagline, fontSize = 13.sp, color = Palette.InkSoft, lineHeight = 19.sp)
}

@Composable
private fun HeroCard(height: Dp, accent: Color, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .shadow(14.dp, RoundedCornerShape(24.dp), clip = false, ambientColor = accent, spotColor = accent)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
    ) {
        content()
    }
}

@Composable
private fun DescBox(text: String, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Card.copy(alpha = 0.75f))
            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(text = text, fontSize = 12.5.sp, color = Palette.InkSoft, lineHeight = 18.sp)
    }
}

@Composable
private fun TipLines(lines: List<String>, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Card.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        lines.forEach {
            Row(modifier = Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.75f)),
                )
                Spacer(Modifier.width(8.dp))
                Text(it, fontSize = 12.sp, color = Palette.InkSoft, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun XiangqiPage(level: Int, onLevel: (Int) -> Unit, onStart: () -> Unit, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 6.dp),
    ) {
        PageHeader("中国象棋", "CHINESE CHESS", "楚河汉界，调兵遣将；你执红先行，与电脑一决高下。", accent)
        Spacer(Modifier.height(12.dp))
        HeroCard(height = 168.dp, accent = accent) {
            XiangqiHero(Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCCFFF8E8))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text("默认棋类", fontSize = 10.5.sp, color = Palette.VermilionDark, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("对战难度", accent)
            Spacer(Modifier.weight(1f))
            Text("当前：${levelName(level)}", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        DifficultyRow(level = level, accent = accent, onSelect = onLevel)
        Spacer(Modifier.height(8.dp))
        DescBox(XQ_DESC[level - 1], accent)
        Spacer(Modifier.height(12.dp))
        TipLines(
            listOf(
                "标准 9×10 棋盘：马蹩腿、象塞眼、炮翻山、兵过河，还含白脸将与将军判定。",
                "点击棋子查看可落点；支持悔棋、认输、重新开始，棋谱用中文记谱实时显示。",
            ),
            accent,
        )
        Spacer(Modifier.height(16.dp))
        PrimaryActionButton(text = "开 始 对 局", accent = accent, onClick = onStart)
    }
}

@Composable
private fun GoPage(
    sizeIdx: Int,
    onSize: (Int) -> Unit,
    level: Int,
    onLevel: (Int) -> Unit,
    playerBlack: Boolean,
    onPlayerBlack: (Boolean) -> Unit,
    onStart: () -> Unit,
    accent: Color,
) {
    val sizeName = listOf("9 路", "13 路", "19 路")[sizeIdx]
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 6.dp),
    ) {
        PageHeader("围棋", "GO", "黑白落子，围地为胜；中国规则数子，白贴 7.5 目。", accent)
        Spacer(Modifier.height(12.dp))
        HeroCard(height = 152.dp, accent = accent) {
            GoHero(Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("棋盘规格", accent)
            Spacer(Modifier.weight(1f))
            Text("已选：$sizeName", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        PillRow(items = listOf("9 路", "13 路", "19 路"), selectedIndex = sizeIdx, accent = accent, onSelect = onSize)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("执子选择", accent)
            Spacer(Modifier.weight(1f))
            Text(if (playerBlack) "你执黑先行" else "你执白后行", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        PillRow(
            items = listOf("执黑先行", "执白后行"),
            selectedIndex = if (playerBlack) 0 else 1,
            accent = accent,
            onSelect = { onPlayerBlack(it == 0) },
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("对战难度", accent)
            Spacer(Modifier.weight(1f))
            Text("当前：${levelName(level)}", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        DifficultyRow(level = level, accent = accent, onSelect = onLevel)
        Spacer(Modifier.height(8.dp))
        DescBox(GO_DESC[level - 1], accent)
        Spacer(Modifier.height(12.dp))
        TipLines(
            listOf(
                "支持提子、打劫、禁入点与数子终局；双方停一手即终局数子。",
                "9 路适合快速入门，19 路最接近正式棋盘；可随时悔棋、停一手或认输。",
            ),
            accent,
        )
        Spacer(Modifier.height(14.dp))
        PrimaryActionButton(text = "开 始 对 局", accent = accent, onClick = onStart)
    }
}

@Composable
private fun JunqiPage(
    four: Boolean,
    onFour: (Boolean) -> Unit,
    hidden: Boolean,
    onHidden: (Boolean) -> Unit,
    level: Int,
    onLevel: (Int) -> Unit,
    onStart: () -> Unit,
    accent: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 6.dp),
    ) {
        PageHeader("军棋", "JUNQI", "排兵布阵、暗度陈仓；夺旗或让对方无子可走即胜。", accent)
        Spacer(Modifier.height(12.dp))
        HeroCard(height = 122.dp, accent = accent) {
            JunqiHero(Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("对战人数", accent)
            Spacer(Modifier.weight(1f))
            Text(if (four) "4 人 · 四国军棋" else "2 人 · 陆战棋", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        PillRow(
            items = listOf("2 人对战", "4 人四国"),
            selectedIndex = if (four) 1 else 0,
            accent = accent,
            onSelect = { onFour(it == 1) },
            subtitles = listOf("与电脑单挑", "对家结盟 2v2"),
        )
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("棋子视野", accent)
            Spacer(Modifier.weight(1f))
            Text(if (hidden) "暗棋 · 隐藏身份" else "明棋 · 全部可见", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        PillRow(
            items = listOf("明棋", "暗棋"),
            selectedIndex = if (hidden) 1 else 0,
            accent = accent,
            onSelect = { onHidden(it == 1) },
            subtitles = listOf("双方棋子亮开", "裁判判子定输赢"),
        )
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("对战难度", accent)
            Spacer(Modifier.weight(1f))
            Text("当前：${levelName(level)}", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        DifficultyRow(level = level, accent = accent, onSelect = onLevel)
        Spacer(Modifier.height(8.dp))
        DescBox(JQ_DESC[level - 1], accent)
        Spacer(Modifier.height(12.dp))
        TipLines(
            listOf(
                if (four) "四国局：你（南）与北家电脑结盟，对抗东西两家；夺旗或困毙对方即胜。"
                else "两人局：你执红先手、电脑执蓝；夺旗或让对方无子可走即胜。",
                "可随机布阵，或点两枚己方棋子互换位置；铁路直行、工兵拐弯、行营免吃均已实现。",
            ),
            accent,
        )
        Spacer(Modifier.height(10.dp))
        PrimaryActionButton(text = "开 始 对 局", accent = accent, onClick = onStart)
    }
}