package com.loomy.yiqu.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import com.loomy.yiqu.game.folk.FolkSpecs
import com.loomy.yiqu.ui.common.NativeText

/** 新增 13 种棋的首页元数据（第 10 页起）。 */
class NewGame(
    val name: String,
    val en: String,
    val tagline: String,
    val kind: String,
    val accent: Color,
    val descs: List<String>,
    val tips: List<String>,
)

val NEW_GAMES: List<NewGame> = listOf(
    NewGame(
        "黑白棋", "OTHELLO", "黑白翻子，8×8 奥赛罗；终局子多者胜。", "othello", Color(0xFF2F6F5E),
        listOf("入门：随手翻子，常把角让给你。", "初级：会翻会吃，但常贪小失大。", "中级：懂得抢角与稳定子，需要认真下。", "高级：算得较深，位置感很好。", "大师：深算全盘，稍一失误就会被翻盘。"),
        listOf("在任意空格落子，夹住的对方棋子在横、竖、斜方向都会被翻成己方颜色。", "无处可下则让手，双方都无子可下时棋子多者胜。"),
    ),
    NewGame(
        "三子棋", "THREE MEN'S MORRIS", "九点三子：先布局，再走子，三子连线者胜。", "line3", Color(0xFF0F766E),
        listOf("入门：电脑随手乱走，随便下都能赢。", "初级：能堵你的三连线，但会漏子。", "中级：懂得占中心、防双威胁。", "高级：算得较深，很少给你机会。", "大师：步步紧逼，一步错就输。"),
        listOf("双方各执三子：先在 3×3 九点上轮流布局，再沿横、竖、斜线路走一步。", "三子连成一线（横、竖、斜）即胜；无路可走判负。"),
    ),
    NewGame(
        "跳井游戏", "TIAOJING", "缺一边的「区」字棋盘，把对手逼到无路可走即胜。", "tiaojing", Color(0xFF7A4E2A),
        listOf("入门：电脑随手走一步。", "初级：会堵你，但也会走错。", "中级：懂得卡位与逼宫。", "高级：算得较深，很难把它憋死。", "大师：一步走错，你就只能「跳井」。"),
        listOf("5 个棋位，双方各 2 子分列上下两角，轮流沿线走一步到相邻空点。", "把对方两子逼到无路可走即胜；先手第一步不能把对方一步憋死。"),
    ),
    NewGame(
        "牛角棋", "HORN", "十三太保棋盘：白子赶黑子进牛角尖，黑子冲到最底排。", "horn", Color(0xFF8C5A2B),
        listOf("入门：黑子不会闪躲，很快被赶进牛角尖。", "初级：会找缝隙，偶尔钻不过去。", "中级：懂得迂回，需要认真围堵。", "高级：一有机会就冲到最底排。", "大师：很难把它逼进牛角尖，小心被它逃脱。"),
        listOf("牛角形 13 点棋盘：你执 2 白子（只能前进或平走），电脑执 1 黑子（可进可退）。", "黑子无路可走即你胜；黑子冲到最底排即电脑胜。"),
    ),
    NewGame(
        "斜方棋", "XIEFANG", "大正方形内接菱形：双方各 5 子，把对手堵死即胜。", "xiefang", Color(0xFF5B5BA8),
        listOf("入门：电脑随手乱走，常常自堵。", "初级：会抢中间的要点。", "中级：懂得留退路、堵你来路。", "高级：算得较深，很难堵住它。", "大师：步步封堵，你的棋子会被慢慢围死。"),
        listOf("13 个棋位（大正方形 + 内接菱形 + 中心），双方各 5 子，轮流沿线走一步到相邻空点。", "把对方全部棋子堵得无路可走即胜。"),
    ),
    NewGame(
        "风暴棋", "WIT STORM", "3×3 叠子棋盘：叠满 4 枚刮起风暴，12 子全上盘者胜。", "witstorm", Color(0xFF6B4A8A),
        listOf("入门：随手放子，不怎么会算风暴。", "初级：会看一眼眼前的风暴。", "中级：懂得用风暴把棋子送到有利位置。", "高级：算得较深，会借连锁风暴翻盘。", "大师：每一步都算到连锁风暴之后。"),
        listOf("轮流把一枚棋子放进 3×3 任意一格（可以叠在棋子上）。", "某格叠满 4 枚就引发风暴：4 枚依次派放到上、右、下、左四格；出界的棋子回到棋主手中。先把手中 12 枚全部放上棋盘者胜。"),
    ),
    NewGame(
        "西瓜棋", "WATERMELON", "圆盘 21 点：走一步、围住没「气」的敌子就能提掉。", "melon", Color(0xFF2F6F5E),
        listOf("入门：电脑随手走，常常自己送子。", "初级：会逃气、偶尔吃你一子。", "中级：懂得连络与围吃。", "高级：算得较深，会切断你的联络。", "大师：步步紧逼，稍不留神就被吃光。"),
        listOf("圆盘 21 个棋位，双方各 6 子分列上下；轮流沿弧线或直线走一步到相邻空点。", "走完后，对方「没气」（相邻点全被占）的整块棋子被提掉；吃光对方棋子或让对方无子可动即胜。"),
    ),
    NewGame(
        "奥雀雀棋", "ALQUERQUE", "5×5 共 25 点：跳吃邻子、吃子强制、可连吃到底。", "alquerque", Color(0xFFB0452F),
        listOf("入门：电脑随手跳，常把棋子送给你吃。", "初级：会吃子，但不会连吃。", "中级：懂得送子设陷阱。", "高级：算得较深，会用强制吃子赚子。", "大师：步步算计，稍有不慎就被连吃。"),
        listOf("5×5 共 25 个棋位（横、竖、斜都相邻），双方各 12 子，中心空着开局。", "走一步到相邻空点；跳过相邻敌子落在其正后方的空位即可吃子，吃子强制、可连吃到底。吃光对方或让对方无子可走即胜。"),
    ),
    NewGame(
        "双人跳棋", "FROG JUMP", "传统换位跳：7 格直线上各 3 子，先换位到对面者胜。", "frog", Color(0xFF2E7D6B),
        listOf("入门：电脑随手走一步。", "初级：会看眼前的两步。", "中级：能算出几步后的局面。", "高级：算得很深，容易让你卡死。", "大师：整盘推演，一步走错就再也换不过来。"),
        listOf("7 个格子：你执红棋在左端 3 格、电脑执蓝棋在右端 3 格，中间留 1 个空格。", "只能向前：走进紧邻空格，或隔一枚棋子跳两格到空位。先把己方 3 子全部换到对面者胜；无路可走判负。"),
    ),
    NewGame(
        "播棋", "KALAH", "每坑 4 子 6 个坑，播种、连走、抢仓——仓多者胜。", "kalah", Color(0xFFB0642F),
        listOf("入门：随便挑坑播，偶尔会送分。", "初级：能看见一步吃子，但算不深。", "中级：会算连走与吃子。", "高级：算得较深，擅长设局抢大仓。", "大师：全盘深算，每一颗石子都算得清清楚楚。"),
        listOf("每方 6 个坑 + 1 个「仓」，开局每坑 4 颗石子。选自己的一个坑，把石子按逆时针一颗颗播进后面的坑（经过对方仓时跳过）。", "最后一颗落进自己的仓可再走一次；落进自己空坑可吃掉对面坑的石子。一方坑空即终局，仓里石子多者胜。"),
    ),
    NewGame(
        "国际跳棋", "INTERNATIONAL DRAUGHTS", "10×10 棋盘、吃子强制、可连吃，兵到底线升王。", "draughts", Color(0xFF394A8C),
        listOf("入门：电脑随手跳，常漏吃你的子。", "初级：会吃子，但不擅长连吃。", "中级：懂得以子换子，防守不漏。", "高级：算得较深，会用强制吃子设局。", "大师：深算多步，攻守兼备，很难占到便宜。"),
        listOf("10×10 深色格，双方各 20 枚棋子。兵只能斜向前走一步，可向前、向后跳吃，吃子强制并要连吃到底。", "兵走到对方底线升为王，王可任意距离行走、隔空吃子。吃光对方或让对方无子可走即胜。"),
    ),
    NewGame(
        "印度双陆棋", "BACKGAMMON", "掷骰走 24 格，十五子先归营者胜。", "backgammon", Color(0xFF7A3B2E),
        listOf("入门：电脑随便走一步。", "初级：会挑看得见的实惠走法。", "中级：懂得归营与打孤子。", "高级：算得较深，知道什么时候该冒险。", "大师：每一步都算到最有利的结果。"),
        listOf("24 个棋位、双方各 15 子。掷两颗骰子，按点数沿棋盘方向前进；落在对方孤子上，就把它打到中间的板点。", "全部棋子进入自家内盘（1~6 点）后可按点数「移离」，先移完 15 子者胜。"),
    ),
    NewGame(
        "飞行棋", "AERO CHESS", "快乐游戏版飞行棋：掷 6 起飞、本色跳 4，再加任务格：再掷 / 后退 / 罚停 / 免死 / 攻击。", "aero", Color(0xFFC9412F),
        listOf("入门：电脑随手选一架飞机走。", "初级：会优先起飞和前进。", "中级：懂得追击、吃掉你的飞机。", "高级：会算计位置，避开危险格。", "大师：步步为营，几乎不给你可乘之机。"),
        listOf("经典规则照旧：掷 6 起飞、掷 6 再掷（三连 6 作废）、本色格跳 4、撞子回机场，4 架先到家者胜。", "机械任务格（落上即触发）：再掷一次 / 后退 4 步 / 罚停一局 / 免死令牌（最多 2 枚，被撞自动抵消）/ 攻击特权（领先的敌机后退 5 步）。"),
    ),
)

private val HERO_BG = mapOf(
    "othello" to listOf(Color(0xFF2F7A5E), Color(0xFF164434)),
    "line3" to listOf(Color(0xFFFFF4DE), Color(0xFFEEDBB6)),
    "tiaojing" to listOf(Color(0xFFF9F0DF), Color(0xFFE9D5B2)),
    "horn" to listOf(Color(0xFFF8EBD6), Color(0xFFE7CBA4)),
    "xiefang" to listOf(Color(0xFFEFEDFF), Color(0xFFDAD4F5)),
    "witstorm" to listOf(Color(0xFF4B3280), Color(0xFF2C1C54)),
    "melon" to listOf(Color(0xFFE9F7EF), Color(0xFFC9E8D8)),
    "alquerque" to listOf(Color(0xFFFFF1E4), Color(0xFFF2D6BD)),
    "frog" to listOf(Color(0xFFEAF8F2), Color(0xFFC7E7DB)),
    "kalah" to listOf(Color(0xFFF7E4C8), Color(0xFFDDB987)),
    "draughts" to listOf(Color(0xFFEDE6D2), Color(0xFFD0C3A2)),
    "backgammon" to listOf(Color(0xFF7B4B2A), Color(0xFF4E2D17)),
    "aero" to listOf(Color(0xFFFFF2E2), Color(0xFFF4D2B4)),
)

/** 新棋种首页插画：按棋种类型画一张简化的棋盘小景。 */
@Composable
fun NewGameHero(kind: String, modifier: Modifier = Modifier) {
    val text = remember { NativeText() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val bg = HERO_BG[kind] ?: listOf(Color(0xFFFFF4E2), Color(0xFFEFD9B6))
        drawRoundRect(brush = Brush.linearGradient(bg), size = size, cornerRadius = CornerRadius(0f, 0f))
        when (kind) {
            "othello", "draughts", "aero" -> drawBoardHero(kind, w, h)
            "kalah" -> drawKalahHero(w, h)
            "witstorm" -> drawWitHero(w, h)
            "frog" -> drawFrogHero(w, h)
            "backgammon" -> drawBackgammonHero(w, h)
            else -> drawFolkHero(kind, w, h)
        }
        // 水印大字
        val name = NEW_GAMES.firstOrNull { it.kind == kind }?.name ?: ""
        text.draw(drawContext.canvas.nativeCanvas, name.take(2), w * 0.84f, h * 0.52f, w * 0.16f, android.graphics.Color.argb(30, 60, 40, 30))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBoardHero(kind: String, w: Float, h: Float) {
    when (kind) {
        "othello" -> {
            val cell = minOf(h * 0.86f, w * 0.46f) / 8f
            val ox = w * 0.16f
            val oy = h * 0.07f
            drawRoundRect(Color(0xFFF2D7A4), Offset(ox - cell * 0.5f, oy - cell * 0.5f), Size(cell * 9, cell * 9), CornerRadius(cell, cell))
            drawRoundRect(Color(0xFF2C7A5C), Offset(ox, oy), Size(cell * 8, cell * 8), CornerRadius(cell * 0.2f, cell * 0.2f))
            for (i in 0..8) {
                drawLine(Color(0xFF0F3324).copy(alpha = 0.6f), Offset(ox + i * cell, oy), Offset(ox + i * cell, oy + 8 * cell), cell * 0.05f)
                drawLine(Color(0xFF0F3324).copy(alpha = 0.6f), Offset(ox, oy + i * cell), Offset(ox + 8 * cell, oy + i * cell), cell * 0.05f)
            }
            val discs = listOf(Triple(4, 4, 1), Triple(3, 4, 2), Triple(4, 3, 2), Triple(3, 3, 1), Triple(5, 4, 2), Triple(2, 3, 1), Triple(4, 5, 1))
            for ((r, c, v) in discs) {
                val cx = ox + (c + 0.5f) * cell
                val cy = oy + (r + 0.5f) * cell
                drawCircle(if (v == 1) Color(0xFF151515) else Color(0xFFF7F7F2), cell * 0.40f, Offset(cx, cy))
            }
        }
        "draughts" -> {
            val cell = minOf(h * 0.84f, w * 0.50f) / 10f
            val ox = w * 0.14f
            val oy = h * 0.08f
            drawRoundRect(Color(0xFFD9BE8E), Offset(ox - cell * 0.4f, oy - cell * 0.4f), Size(cell * 10.8f, cell * 10.8f), CornerRadius(cell, cell))
            for (r in 0..9) for (c in 0..9) {
                val dark = (r + c) % 2 == 1
                drawRect(if (dark) Color(0xFF6E4A2A) else Color(0xFFF4E6C8), Offset(ox + c * cell, oy + r * cell), Size(cell, cell))
                if (dark && (r <= 2 || r >= 8)) {
                    val white = r >= 8
                    val cx = ox + (c + 0.5f) * cell
                    val cy = oy + (r + 0.5f) * cell
                    drawCircle(if (white) Color(0xFFF8F0DC) else Color(0xFF26313D), cell * 0.42f, Offset(cx, cy))
                }
            }
        }
        "aero" -> {
            val side = minOf(h * 0.92f, w * 0.46f)
            val ox = w * 0.15f
            val oy = (h - side) / 2f
            val cols = arrayOf(Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFFF2B01E), Color(0xFFD84343))
            val m = side * 0.08f
            val step = (side - 2 * m) / 13f
            for (t in 0 until 52) {
                val s = t / 13; val k = t % 13
                val pos = (k + 0.5f) * step
                val cx: Float; val cy: Float
                when (s) {
                    0 -> { cx = ox + m + pos; cy = oy + m }
                    1 -> { cx = ox + side - m; cy = oy + m + pos }
                    2 -> { cx = ox + side - m - pos; cy = oy + side - m }
                    else -> { cx = ox + m; cy = oy + side - m - pos }
                }
                val col = cols[t % 4]
                drawRoundRect(col.copy(alpha = 0.9f), Offset(cx - step * 0.4f, cy - step * 0.4f), Size(step * 0.8f, step * 0.8f), CornerRadius(step * 0.22f, step * 0.22f))
            }
            drawCircle(Color(0xFFD84343), step * 0.42f, Offset(ox + side * 0.5f, oy + side * 0.74f))
            drawCircle(Color.White, step * 0.18f, Offset(ox + side * 0.5f, oy + side * 0.74f))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKalahHero(w: Float, h: Float) {
    val cx = w * 0.36f
    val cy = h * 0.5f
    val bw = minOf(w * 0.56f, h * 1.5f)
    val bh = h * 0.68f
    drawRoundRect(
        Brush.linearGradient(listOf(Color(0xFFE3BD82), Color(0xFFB4844A))),
        Offset(cx - bw / 2, cy - bh / 2), Size(bw, bh), CornerRadius(bh * 0.2f, bh * 0.2f),
    )
    val r = bh * 0.16f
    for (i in 0 until 3) {
        drawCircle(Color(0xFF6B4421), r * 1.35f, Offset(cx - bw * 0.28f + i * bw * 0.28f, cy - bh * 0.22f))
        drawCircle(Color(0xFF6B4421), r * 1.35f, Offset(cx - bw * 0.28f + i * bw * 0.28f, cy + bh * 0.22f))
    }
    for (k in 0 until 3) {
        drawCircle(Color(0xFFF3E6C8), r * 0.32f, Offset(cx - bw * 0.28f + 0.9f * k * bw * 0.28f / 3f - bw * 0.04f, cy + bh * 0.22f))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWitHero(w: Float, h: Float) {
    val side = minOf(h * 0.8f, w * 0.44f)
    val ox = w * 0.18f
    val oy = (h - side) / 2f
    for (r in 0..2) for (c in 0..2) {
        drawRoundRect(Color(0x33FFFFFF), Offset(ox + c * side / 3 + 4f, oy + r * side / 3 + 4f), Size(side / 3 - 8f, side / 3 - 8f), CornerRadius(side * 0.04f, side * 0.04f))
    }
    val counts = intArrayOf(2, 1, 3, 1, 4, 2, 3, 2, 1)
    for (i in 0..8) {
        val r = i / 3; val c = i % 3
        val x = ox + (c + 0.5f) * side / 3
        val baseY = oy + (r + 0.8f) * side / 3
        for (k in 0 until minOf(counts[i], 4)) {
            val owner = (i + k) % 2 == 0
            drawCircle(if (owner) Color(0xFFE85D4A) else Color(0xFF3E8ED0), side * 0.062f, Offset(x, baseY - k * side * 0.036f))
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrogHero(w: Float, h: Float) {
    val cy = h * 0.5f
    val cell = w * 0.56f / 7f
    val ox = w * 0.14f
    for (i in 0..6) {
        val cx = ox + (i + 0.5f) * cell
        drawCircle(Color(0xFF9CC5B5).copy(alpha = 0.7f), cell * 0.40f, Offset(cx, cy))
        drawCircle(Color(0xFF5E9C87), cell * 0.40f, Offset(cx, cy), style = Stroke(cell * 0.05f))
        if (i <= 2) drawCircle(Color(0xFFD2482F), cell * 0.32f, Offset(cx, cy))
        if (i >= 4) drawCircle(Color(0xFF2B3A80), cell * 0.32f, Offset(cx, cy))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackgammonHero(w: Float, h: Float) {
    val ox = w * 0.14f
    val bw = w * 0.52f
    for (col in 0..11) {
        val cx = ox + (col + 0.5f) * bw / 12f
        val light = col % 2 == 0
        val c = if (light) Color(0xFFF3E2C2) else Color(0xFF2C5F4E)
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx - bw * 0.038f, 0f)
            lineTo(cx + bw * 0.038f, 0f)
            lineTo(cx, h * 0.44f)
            close()
        }
        drawPath(p, c)
        val p2 = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx - bw * 0.038f, h)
            lineTo(cx + bw * 0.038f, h)
            lineTo(cx, h * 0.56f)
            close()
        }
        drawPath(p2, c)
    }
    drawRect(Color(0xFF3A2415), Offset(0f, h * 0.455f), Size(w, h * 0.09f))
    for (i in 0..3) {
        drawCircle(Color(0xFFF0E6D0), h * 0.055f, Offset(ox + bw * 0.16f, h * 0.93f - i * h * 0.055f * 1.7f))
        drawCircle(Color(0xFF26313D), h * 0.055f, Offset(ox + bw * 0.86f, h * 0.07f + i * h * 0.055f * 1.7f))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFolkHero(kind: String, w: Float, h: Float) {
    val spec = when (kind) {
        "line3" -> FolkSpecs.LINE3
        "tiaojing" -> FolkSpecs.TIAOJING
        "horn" -> FolkSpecs.HORN
        "xiefang" -> FolkSpecs.XIEFANG
        "melon" -> FolkSpecs.MELON
        else -> FolkSpecs.ALQUERQUE
    }
    val scale = minOf(w * 0.46f / (spec.xs.maxOrNull()!! - spec.xs.minOrNull()!!), h * 0.84f / (spec.ys.maxOrNull()!! - spec.ys.minOrNull()!!))
    val ox = w * 0.17f - spec.xs.minOrNull()!! * scale + (w * 0.46f - (spec.xs.maxOrNull()!! - spec.xs.minOrNull()!!) * scale) / 2f
    val oy = (h - (spec.ys.maxOrNull()!! - spec.ys.minOrNull()!!) * scale) / 2f - spec.ys.minOrNull()!! * scale
    fun x(i: Int) = ox + spec.xs[i] * scale
    fun y(i: Int) = oy + spec.ys[i] * scale
    var mn = Float.MAX_VALUE
    for (i in 0 until spec.n) for (j in spec.adj[i]) if (j > i) {
        val d = kotlin.math.hypot((spec.xs[i] - spec.xs[j]).toDouble(), (spec.ys[i] - spec.ys[j]).toDouble()).toFloat()
        if (d < mn) mn = d
    }
    val u = mn * scale
    val dark = kind == "witstorm" || kind == "melon"
    val lineCol = if (dark) Color(0xFFE8D9FF).copy(alpha = 0.35f) else Color(0xFF6B5230).copy(alpha = 0.7f)
    for (i in 0 until spec.n) for (j in spec.adj[i]) if (j > i) drawLine(lineCol, Offset(x(i), y(i)), Offset(x(j), y(j)), u * 0.13f, cap = StrokeCap.Round)
    val st = com.loomy.yiqu.game.folk.FolkGame(spec).initial()
    for (i in 0 until spec.n) {
        drawCircle(lineCol, u * 0.14f, Offset(x(i), y(i)))
        val v = st.b[i]
        if (v != 0) {
            drawCircle(if (v == 1) Color(0xFFD2482F) else Color(0xFF2B3A55), u * 0.38f, Offset(x(i), y(i)))
            drawCircle(Color.White.copy(alpha = 0.7f), u * 0.14f, Offset(x(i), y(i)))
        }
    }
}