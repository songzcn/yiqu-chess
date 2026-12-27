
package com.loomy.yiqu.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import com.loomy.yiqu.i18n.I18n
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.ui.common.DifficultyRow
import com.loomy.yiqu.ui.common.LanActionButton
import com.loomy.yiqu.ui.common.DotIndicator
import com.loomy.yiqu.ui.common.PillRow
import com.loomy.yiqu.ui.common.PrimaryActionButton
import com.loomy.yiqu.ui.common.SectionLabel
import com.loomy.yiqu.ui.common.levelEmoji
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




private val CHESS_DESC = listOf(
    "只看一步，常把大子送到你嘴边，适合熟悉走法。",
    "能算两步，会吃白送的子，但偶尔漏看战术。",
    "三步搜索，懂得子力交换与基本杀王套路。",
    "五步以上深算，抓住你的失误就会一路压制。",
    "全力思考，开局、中局、残局都很扎实。",
)
private val SHOGI_DESC = listOf(
    "随手落子，偶尔会把持驹送回给你。",
    "懂得吃子与守王，偶尔判断失误。",
    "会围玉、会打入，中盘较量有来有回。",
    "算路较深，善于用持驹组织攻势。",
    "深算强攻，稍不留神就会被将死。",
)
private val DSQ_DESC = listOf(
    "随意走子，常把大子送进陷阱。",
    "会吃子与躲避，偶尔判断失误。",
    "懂得鼠象相克与狮虎跳河，攻守有度。",
    "算路较深，守穴护子很到位。",
    "全力进攻，别让它摸到你的兽穴。",
)
private val CHECKERS_DESC = listOf(
    "随手跳跳，常常原地打转。",
    "会往对面角赶，但不太会连跳。",
    "懂得连跳与占位，有来有回。",
    "路线清晰，尽量不动后排棋子。",
    "深算几步，连跳路线安排得很满。",
)
private val BS_DESC = listOf(
    "乱打一通，全凭运气撞船。",
    "打中后会试探邻格，还会用棋盘格隔行搜索。",
    "用概率密度猜你的舰船位置，命中率明显更高。",
    "密度法 + 精确推断，很快就会顺着命中格找到整艘船。",
    "算无遗策，你的每一艘船都藏不住。",
)
private val GOMOKU_DESC = listOf(
    "只盯着眼前一两步，偶尔会漏防活三。",
    "会堵活三、冲四，但进攻不够连贯。",
    "攻守兼备，懂得制造双威胁。",
    "算得较深，活三冲四都难逃它的眼睛。",
    "全力计算，一个不小心就会被它连成五子。",
)
private val TTT_DESC = listOf(
    "电脑经常走错，随便下也能赢。",
    "一半认真一半放水，容易抓住失误。",
    "偶尔失误，需要抓住机会。",
    "几乎不犯错，要靠双威胁才能赢。",
    "完美计算、永不失误——最多只能逼平。",
)


private val CHESS_TIPS = listOf(
    "含王车易位、吃过路兵、兵升变，以及将死 / 逼和 / 50 回合 / 三次重复局面判定。",
    "棋子用 ♚♛♜♝♞♟ 字形绘制：白棋为浅色描边、黑棋为深色；点击棋子看可走格。",
)
private val SHOGI_TIPS = listOf(
    "吃掉的棋子进入「持驹」可再打入；进入对方阵地可升变；歩/香/桂有最低升变与打入限制。",
    "点击下方持驹选中，再点棋盘空点打入；「王手」时必须应将。",
)
private val DSQ_TIPS = listOf(
    "象>狮>虎>豹>狼>狗>猫>鼠；鼠可吃象、象不能吃鼠；鼠可下水，狮虎可跳河（河中有鼠则被挡）。",
    "对方陷阱里的棋子可被任意棋子吃；进入对方兽穴即胜，吃光或困毙对手也算胜。",
)
private val CHECKERS_TIPS = listOf(
    "可走一步相邻空位，或跳过相邻棋子落到其后的空位，并可连续跳（一次走子可连跳多步）。",
    "先把 10 枚棋子全部送进对面角者胜；连续 3 次重复局面判和。",
)
private val BS_TIPS = listOf(
    "每方 5 艘舰船：航母 5 格、战列舰 4 格、巡洋舰 3 格、潜艇 3 格、驱逐舰 2 格。",
    "先随机布阵再开战；点击左侧敌方海域开火，命中橙色、击沉整船变红，先击沉对方全部舰船者胜。",
)
private val GOMOKU_TIPS = listOf(
    "15×15 棋盘，无禁手自由规则：横、竖、斜任意方向先连成 5 子（含以上）者胜。",
    "活三、冲四要第一时间处理；电脑会算攻防与「对手最佳应手」。",
)
private val TTT_TIPS = listOf(
    "3×3 棋盘，横、竖、斜先连成三子者胜，九格填满则平局。",
    "大师级电脑使用完美 minimax，从不失误——最多只能逼平它。",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onLanStart: (page: Int, level: Int, opt: Int) -> Unit,
    onStartXiangqi: (Int) -> Unit,
    onStartGo: (size: Int, level: Int, playerBlack: Boolean) -> Unit,
    onStartJunqi: (fourPlayer: Boolean, hidden: Boolean, level: Int) -> Unit,
    onStartChess: (Int) -> Unit,
    onStartShogi: (Int) -> Unit,
    onStartDsq: (Int) -> Unit,
    onStartCheckers: (Int) -> Unit,
    onStartBattleship: (Int) -> Unit,
    onStartGomoku: (Int) -> Unit,
    onStartTtt: (Int) -> Unit,
    onStartNew: (Int, Int) -> Unit = { _, _ -> },
) {
    val pagerState = rememberPagerState(pageCount = { 23 })
    val scope = rememberCoroutineScope()

    // 各棋类的选择状态
    var xqLevel by rememberSaveable { mutableIntStateOf(2) }
    var goSizeIdx by rememberSaveable { mutableIntStateOf(0) }
    var goLevel by rememberSaveable { mutableIntStateOf(2) }
    var goBlack by rememberSaveable { mutableStateOf(true) }
    var jqFour by rememberSaveable { mutableStateOf(false) }
    var jqHidden by rememberSaveable { mutableStateOf(true) }
    var jqLevel by rememberSaveable { mutableIntStateOf(2) }
    var chessLevel by rememberSaveable { mutableIntStateOf(2) }
    var shogiLevel by rememberSaveable { mutableIntStateOf(2) }
    var dsqLevel by rememberSaveable { mutableIntStateOf(2) }
    var chkLevel by rememberSaveable { mutableIntStateOf(2) }
    var bsLevel by rememberSaveable { mutableIntStateOf(2) }
    var gkLevel by rememberSaveable { mutableIntStateOf(2) }
    var tttLevel by rememberSaveable { mutableIntStateOf(2) }
    var newLevels by rememberSaveable { mutableStateOf(List(13) { 2 }) }

    val accentXq = Palette.Vermilion
    val accentGo = Palette.Jade
    val accentJq = Palette.Olive
    val accentChess = Palette.Slate
    val accentShogi = Palette.VermilionDark
    val accentDsq = Color(0xFF8C5A2B)
    val accentChk = Color(0xFF0F766E)
    val accentBs = Color(0xFF2F6F8E)
    val accentGk = Color(0xFF7A4E2A)
    val accentTtt = Color(0xFF6B4A8A)
    val accents = listOf(accentXq, accentGo, accentJq, accentChess, accentShogi, accentDsq, accentChk, accentBs, accentGk, accentTtt) + NEW_GAMES.map { it.accent }
    val tabs = listOf("中国象棋", "围棋", "军棋", "国际象棋", "日本将棋", "斗兽棋", "跳棋", "海战棋", "五子棋", "井字棋") + NEW_GAMES.map { it.name }
    val current = pagerState.currentPage

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF3E1), Color(0xFFFFF8EF), Color(0xFFEAF5FF), Color(0xFFE3FBF2)))),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .widthIn(max = 1560.dp)
                .align(Alignment.TopCenter),
        ) {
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
                    Text("弈", color = Color.White, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp)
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
                    Text("棋乐无穷 · 23 种棋 · 人机 + 联机", fontSize = 11.5.sp, color = Palette.InkSoft, letterSpacing = 0.5.sp)
                }
                // 中/英 语言切换（默认跟随系统，这里可手动切）
                val ctx0 = LocalContext.current
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.Card.copy(alpha = 0.85f))
                        .border(1.dp, Color(0xFFE2DDEF), RoundedCornerShape(12.dp))
                        .clickable {
                            val en = I18n.toggle()
                            ctx0.getSharedPreferences("yiqu_prefs", Context.MODE_PRIVATE)
                                .edit().putString("lang", if (en) "en" else "zh").apply()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (I18n.english) "中文" else "EN",
                        fontSize = 12.sp,
                        color = Palette.Ink,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // 棋类下拉选择（23 种棋，点开即可选择）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GamePicker(current = current, tabs = tabs, accents = accents) { i ->
                    scope.launch { pagerState.animateScrollToPage(i) }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${current + 1} / ${tabs.size}",
                    fontSize = 12.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium,
                )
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
                    0 -> XiangqiPage(level = xqLevel, onLevel = { xqLevel = it }, onStart = { onStartXiangqi(xqLevel) }, accent = accentXq, onLan = { onLanStart(0, xqLevel, 0) })
                    1 -> GoPage(
                        sizeIdx = goSizeIdx, onSize = { goSizeIdx = it }, level = goLevel, onLevel = { goLevel = it },
                        playerBlack = goBlack, onPlayerBlack = { goBlack = it },
                        onStart = { onStartGo(listOf(9, 13, 19)[goSizeIdx], goLevel, goBlack) }, accent = accentGo,
                        onLan = { onLanStart(1, goLevel, goSizeIdx) },
                    )
                    2 -> JunqiPage(
                        four = jqFour, onFour = { jqFour = it }, hidden = jqHidden, onHidden = { jqHidden = it },
                        level = jqLevel, onLevel = { jqLevel = it }, onStart = { onStartJunqi(jqFour, jqHidden, jqLevel) }, accent = accentJq,
                        onLan = { onLanStart(2, jqLevel, if (jqHidden) 1 else 0) },
                    )
                    3 -> SimpleGamePage(
                        "国际象棋", "CHESS", "王车易位、吃过路兵、兵升变；你执白先行，将死对方王。", accentChess,
                        hero = { ChessHero(Modifier.fillMaxSize()) },
                        level = chessLevel, onLevel = { chessLevel = it }, descs = CHESS_DESC, tips = CHESS_TIPS,
                        onStart = { onStartChess(chessLevel) },
                        onLan = { onLanStart(3, chessLevel, 0) },
                    )
                    4 -> SimpleGamePage(
                        "日本将棋", "SHOGI", "吃子入持驹、可升变、可打入；你执先手（▲），将死对方玉将。", accentShogi,
                        hero = { ShogiHero(Modifier.fillMaxSize()) },
                        level = shogiLevel, onLevel = { shogiLevel = it }, descs = SHOGI_DESC, tips = SHOGI_TIPS,
                        onStart = { onStartShogi(shogiLevel) },
                        onLan = { onLanStart(4, shogiLevel, 0) },
                    )
                    5 -> SimpleGamePage(
                        "斗兽棋", "DOU SHOU QI", "象狮虎豹狼狗猫鼠相克；鼠可下水、狮虎跳河、入穴即胜。", accentDsq,
                        hero = { DsqHero(Modifier.fillMaxSize()) },
                        level = dsqLevel, onLevel = { dsqLevel = it }, descs = DSQ_DESC, tips = DSQ_TIPS,
                        onStart = { onStartDsq(dsqLevel) },
                        onLan = { onLanStart(5, dsqLevel, 0) },
                    )
                    6 -> SimpleGamePage(
                        "跳棋", "CHINESE CHECKERS", "走一步或连跳；先把 10 枚棋子全部送进对面角者胜。", accentChk,
                        hero = { CheckersHero(Modifier.fillMaxSize()) },
                        level = chkLevel, onLevel = { chkLevel = it }, descs = CHECKERS_DESC, tips = CHECKERS_TIPS,
                        onStart = { onStartCheckers(chkLevel) },
                        onLan = { onLanStart(6, chkLevel, 0) },
                    )
                    7 -> SimpleGamePage(
                        "海战棋", "BATTLESHIP", "10×10 海域，先击沉对方 5 艘舰船的舰队者胜。", accentBs,
                        hero = { BattleshipHero(Modifier.fillMaxSize()) },
                        level = bsLevel, onLevel = { bsLevel = it }, descs = BS_DESC, tips = BS_TIPS,
                        onStart = { onStartBattleship(bsLevel) },
                    )
                    8 -> SimpleGamePage(
                        "五子棋", "GOMOKU", "15×15 棋盘，横竖斜先连成五子者胜（无禁手）。", accentGk,
                        hero = { GomokuHero(Modifier.fillMaxSize()) },
                        level = gkLevel, onLevel = { gkLevel = it }, descs = GOMOKU_DESC, tips = GOMOKU_TIPS,
                        onStart = { onStartGomoku(gkLevel) },
                        onLan = { onLanStart(8, gkLevel, 0) },
                    )
                    9 -> SimpleGamePage(
                        "井字棋", "TIC-TAC-TOE", "3×3 棋盘，先连成三子者胜；大师级电脑永不失误。", accentTtt,
                        hero = { TttHero(Modifier.fillMaxSize()) },
                        level = tttLevel, onLevel = { tttLevel = it }, descs = TTT_DESC, tips = TTT_TIPS,
                        onStart = { onStartTtt(tttLevel) },
                        onLan = { onLanStart(9, tttLevel, 0) },
                    )
                    else -> {
                        val g = NEW_GAMES[page - 10]
                        SimpleGamePage(
                            g.name, g.en, g.tagline, g.accent,
                            hero = { NewGameHero(g.kind, Modifier.fillMaxSize()) },
                            level = newLevels[page - 10],
                            onLevel = { lv -> newLevels = newLevels.toMutableList().also { it[page - 10] = lv } },
                            descs = g.descs, tips = g.tips,
                            onStart = { onStartNew(page, newLevels[page - 10]) },
                            onLan = { onLanStart(page, newLevels[page - 10], 0) },
                        )
                    }
                }
            }

            // 底部：页面指示 + 滑动提示
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp, top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DotIndicator(count = 23, current = current, accent = accents[current], dotSize = 6.dp)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${current + 1} / 23 · ← 左右滑动，切换棋类 →",
                    fontSize = 11.sp, color = Palette.InkFaint, letterSpacing = 1.sp,
                )
            }
        }
    }
}

@Composable
private fun PageHeader(cn: String, en: String, tagline: String, accent: Color, wide: Boolean = false) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(cn, fontSize = if (wide) 36.sp else 32.sp, fontWeight = FontWeight.Black, color = Palette.Ink)
        Spacer(Modifier.width(10.dp))
        Text(
            en,
            fontSize = if (wide) 13.sp else 11.sp,
            color = accent.copy(alpha = 0.8f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
    Spacer(Modifier.height(2.dp))
    Text(tagline, fontSize = if (wide) 15.sp else 13.sp, color = Palette.InkSoft, lineHeight = if (wide) 23.sp else 19.sp)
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
private fun DescBox(text: String, accent: Color, modifier: Modifier = Modifier, wide: Boolean = false) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Card.copy(alpha = 0.75f))
            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(text = text, fontSize = if (wide) 14.sp else 12.5.sp, color = Palette.InkSoft, lineHeight = if (wide) 21.sp else 18.sp)
    }
}

@Composable
private fun TipLines(lines: List<String>, accent: Color, wide: Boolean = false) {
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
                Text(it, fontSize = if (wide) 13.5.sp else 12.sp, color = Palette.InkSoft, lineHeight = if (wide) 20.sp else 18.sp)
            }
        }
    }
}


/**
 * 自适应首页页面骨架：
 * - 手机/窄屏：单列竖向滚动；
 * - 平板/宽屏（≥840dp，如 一加平板 2 Pro 1696×1200dp）：左右双栏，
 *   左栏放大插画与简介，右栏集中难度/选项/提示/按钮，一屏尽览。
 */
@Composable
private fun AdaptivePage(
    header: @Composable (wide: Boolean) -> Unit,
    hero: @Composable (height: Dp) -> Unit,
    desc: @Composable (wide: Boolean) -> Unit,
    options: @Composable (wide: Boolean) -> Unit,
    tips: @Composable (wide: Boolean) -> Unit,
    actions: @Composable (wide: Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val heroH = if (wide) (maxHeight * 0.44f).coerceIn(190.dp, 340.dp) else 132.dp
        if (!wide) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 6.dp),
            ) {
                header(false)
                Spacer(Modifier.height(10.dp))
                hero(heroH)
                Spacer(Modifier.height(12.dp))
                options(false)
                Spacer(Modifier.height(8.dp))
                desc(false)
                Spacer(Modifier.height(10.dp))
                tips(false)
                Spacer(Modifier.height(12.dp))
                actions(false)
                Spacer(Modifier.height(8.dp))
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(end = 16.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    header(true)
                    Spacer(Modifier.height(14.dp))
                    hero(heroH)
                    Spacer(Modifier.height(14.dp))
                    desc(true)
                }
                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    options(true)
                    Spacer(Modifier.height(12.dp))
                    tips(true)
                    Spacer(Modifier.height(16.dp))
                    actions(true)
                }
            }
        }
    }
}

@Composable
private fun DifficultyBlock(level: Int, onLevel: (Int) -> Unit, accent: Color, wide: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionLabel("对战难度", accent)
        Spacer(Modifier.weight(1f))
        Text("当前：${levelName(level)}", fontSize = if (wide) 14.sp else 12.sp, color = accent, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(if (wide) 10.dp else 8.dp))
    DifficultyRow(level = level, accent = accent, onSelect = onLevel, wide = wide)
}

@Composable
private fun StartActions(accent: Color, onStart: () -> Unit, onLan: (() -> Unit)?, wide: Boolean) {
    PrimaryActionButton(text = "开 始 对 局", accent = accent, onClick = onStart, wide = wide)
    if (onLan != null) {
        Spacer(Modifier.height(if (wide) 10.dp else 8.dp))
        LanActionButton(accent = accent, onClick = onLan, wide = wide)
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun OptionLabel(text: String, value: String, accent: Color, wide: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionLabel(text, accent)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = if (wide) 14.sp else 12.sp, color = accent, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(if (wide) 10.dp else 8.dp))
}

@Composable
private fun SimpleGamePage(
    title: String,
    en: String,
    tagline: String,
    accent: Color,
    hero: @Composable () -> Unit,
    level: Int,
    onLevel: (Int) -> Unit,
    descs: List<String>,
    tips: List<String>,
    onStart: () -> Unit,
    onLan: (() -> Unit)? = null,
) {
    AdaptivePage(
        header = { wide -> PageHeader(title, en, tagline, accent, wide) },
        hero = { h -> HeroCard(height = h, accent = accent) { hero() } },
        desc = { wide -> DescBox(descs[(level - 1).coerceIn(0, 4)], accent, wide = wide) },
        options = { wide -> DifficultyBlock(level, onLevel, accent, wide) },
        tips = { wide -> TipLines(tips, accent, wide) },
        actions = { wide -> StartActions(accent, onStart, onLan, wide) },
    )
}

@Composable
private fun XiangqiPage(
    level: Int, onLevel: (Int) -> Unit, onStart: () -> Unit, accent: Color, onLan: (() -> Unit)? = null,
) {
    AdaptivePage(
        header = { wide -> PageHeader("中国象棋", "XIANGQI", "九宫楚河、车马炮兵；你将执红先行，将死对方将帅。", accent, wide) },
        hero = { h -> HeroCard(height = h, accent = accent) { XiangqiHero(Modifier.fillMaxSize()) } },
        desc = { wide -> DescBox(XQ_DESC[(level - 1).coerceIn(0, 4)], accent, wide = wide) },
        options = { wide -> DifficultyBlock(level, onLevel, accent, wide) },
        tips = {
            wide -> TipLines(
                listOf(
                    "标准 9×10 棋盘：马蹩腿、象塞眼、炮翻山、兵过河，还含白脸将与将军判定。",
                    "点击棋子查看可落点；支持悔棋、认输、重新开始，棋谱用中文记谱实时显示。",
                ),
                accent, wide,
            )
        },
        actions = { wide -> StartActions(accent, onStart, onLan, wide) },
    )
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
    onLan: (() -> Unit)? = null,
) {
    val sizeName = listOf("9 路", "13 路", "19 路")[sizeIdx]
    AdaptivePage(
        header = { wide -> PageHeader("围棋", "GO", "黑白落子，围地为胜；中国规则数子，白贴 7.5 目。", accent, wide) },
        hero = { h -> HeroCard(height = h, accent = accent) { GoHero(Modifier.fillMaxSize()) } },
        desc = { wide -> DescBox(GO_DESC[(level - 1).coerceIn(0, 4)], accent, wide = wide) },
        options = { wide ->
            OptionLabel("棋盘规格", "已选：$sizeName", accent, wide)
            PillRow(items = listOf("9 路", "13 路", "19 路"), selectedIndex = sizeIdx, accent = accent, onSelect = onSize)
            Spacer(Modifier.height(if (wide) 14.dp else 12.dp))
            OptionLabel("执子选择", if (playerBlack) "你执黑先行" else "你执白后行", accent, wide)
            PillRow(
                items = listOf("执黑先行", "执白后行"),
                selectedIndex = if (playerBlack) 0 else 1,
                accent = accent,
                onSelect = { onPlayerBlack(it == 0) },
            )
            Spacer(Modifier.height(if (wide) 14.dp else 12.dp))
            DifficultyBlock(level, onLevel, accent, wide)
        },
        tips = {
            wide -> TipLines(
                listOf(
                    "支持提子、打劫、禁入点与数子终局；双方停一手即终局数子。",
                    "9 路适合快速入门，19 路最接近正式棋盘；可随时悔棋、停一手或认输。",
                ),
                accent, wide,
            )
        },
        actions = { wide -> StartActions(accent, onStart, onLan, wide) },
    )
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
    onLan: (() -> Unit)? = null,
) {
    AdaptivePage(
        header = { wide -> PageHeader("军棋", "JUNQI", "排兵布阵、暗度陈仓；夺旗或让对方无子可走即胜。", accent, wide) },
        hero = { h -> HeroCard(height = h, accent = accent) { JunqiHero(Modifier.fillMaxSize()) } },
        desc = { wide -> DescBox(JQ_DESC[(level - 1).coerceIn(0, 4)], accent, wide = wide) },
        options = { wide ->
            OptionLabel("对战人数", if (four) "4 人 · 四国军棋" else "2 人 · 陆战棋", accent, wide)
            PillRow(
                items = listOf("2 人对战", "4 人四国"),
                selectedIndex = if (four) 1 else 0,
                accent = accent,
                onSelect = { onFour(it == 1) },
                subtitles = listOf("与电脑单挑", "对家结盟 2v2"),
            )
            Spacer(Modifier.height(if (wide) 12.dp else 9.dp))
            OptionLabel("棋子视野", if (hidden) "暗棋 · 隐藏身份" else "明棋 · 全部可见", accent, wide)
            PillRow(
                items = listOf("明棋", "暗棋"),
                selectedIndex = if (hidden) 1 else 0,
                accent = accent,
                onSelect = { onHidden(it == 1) },
                subtitles = listOf("双方棋子亮开", "裁判判子定输赢"),
            )
            Spacer(Modifier.height(if (wide) 14.dp else 9.dp))
            DifficultyBlock(level, onLevel, accent, wide)
        },
        tips = {
            wide -> TipLines(
                listOf(
                    if (four) "四国局：你（南）与北家电脑结盟，对抗东西两家；夺旗或困毙对方即胜。"
                    else "两人局：你执红先手、电脑执蓝；夺旗或让对方无子可走即胜。",
                    "可随机布阵，或点两枚己方棋子互换位置；铁路直行、工兵拐弯、行营免吃均已实现。",
                ),
                accent, wide,
            )
        },
        actions = { wide -> StartActions(accent, onStart, onLan, wide) },
    )
}

/** 棋类下拉选择器：显示当前棋种，点开后按分组列出全部 23 种棋。 */
@Composable
private fun GamePicker(
    current: Int,
    tabs: List<String>,
    accents: List<Color>,
    onPick: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val accent = accents[current]
    val groups = listOf(
        "经典棋类 · 10 种" to (0 until 10).toList(),
        "民间与趣味棋 · 13 种" to (10 until tabs.size).toList(),
    )
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.Card)
                .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .clickable { open = true }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = tabs[current],
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = Palette.Ink,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text("▾", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = accent)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier
                .widthIn(min = 232.dp, max = 300.dp)
                .heightIn(max = 440.dp),
        ) {
            groups.forEach { (title, indices) ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 8.dp, bottom = 2.dp, end = 16.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Palette.InkFaint,
                        letterSpacing = 0.6.sp,
                    )
                }
                indices.forEach { i ->
                    val selected = i == current
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accents[i]),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = tabs[i],
                                    fontSize = 15.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) accents[i] else Palette.Ink,
                                )
                                if (selected) {
                                    Spacer(Modifier.weight(1f))
                                    Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accents[i])
                                }
                            }
                        },
                        onClick = {
                            open = false
                            onPick(i)
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    )
                }
            }
        }
    }
}
