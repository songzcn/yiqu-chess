package com.loomy.yiqu.ui.folk

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.game.folk.FolkGame
import com.loomy.yiqu.game.folk.FolkKind
import com.loomy.yiqu.game.folk.FolkMove
import com.loomy.yiqu.game.folk.FolkSpec
import com.loomy.yiqu.game.folk.FolkSpecs
import com.loomy.yiqu.game.folk.FolkState
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.EVENT_LEAVE
import com.loomy.yiqu.ui.common.EVENT_RESTART
import com.loomy.yiqu.ui.common.EVENT_RESIGN
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.LanEventEffect
import com.loomy.yiqu.ui.common.NativeText
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.levelLabel
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

class FolkGeom(val w: Float, val h: Float, val spec: FolkSpec) {
    private val minX = spec.xs.minOrNull() ?: 0f
    private val maxX = spec.xs.maxOrNull() ?: 1f
    private val minY = spec.ys.minOrNull() ?: 0f
    private val maxY = spec.ys.maxOrNull() ?: 1f
    val scale: Float = minOf(w * 0.87f / (maxX - minX).coerceAtLeast(0.01f), h * 0.87f / (maxY - minY).coerceAtLeast(0.01f))
    /** 底板留白（随棋盘尺寸缩放）。 */
    val pad: Float = 0.06f * minOf((maxX - minX) * scale, (maxY - minY) * scale)
    val ox: Float = (w - (maxX - minX) * scale) / 2f - minX * scale
    val oy: Float = (h - (maxY - minY) * scale) / 2f - minY * scale
    /** 最短连线的长度（像素），所有棋子 / 标记的尺寸都以它为基准。 */
    val unit: Float = run {
        var mn = Float.MAX_VALUE
        for (i in 0 until spec.n) for (j in spec.adj[i]) if (j > i) {
            val dx = spec.xs[i] - spec.xs[j]
            val dy = spec.ys[i] - spec.ys[j]
            val d = kotlin.math.sqrt(dx * dx + dy * dy)
            if (d < mn) mn = d
        }
        if (mn == Float.MAX_VALUE) scale * 0.2f else mn * scale
    }
    fun x(i: Int): Float = ox + spec.xs[i] * scale
    fun y(i: Int): Float = oy + spec.ys[i] * scale
    fun nearest(px: Float, py: Float): Int {
        var best = -1
        var bd = Float.MAX_VALUE
        for (i in 0 until spec.n) {
            val dx = x(i) - px
            val dy = y(i) - py
            val d = dx * dx + dy * dy
            if (d < bd) { bd = d; best = i }
        }
        return if (bd <= (0.30f * scale) * (0.30f * scale)) best else -1
    }
}

/** 棋种文字说明（规则 / 难度描述）。 */
object FolkInfo {
    fun rules(id: String): String = when (id) {
        "line3" -> "双方各执三子。先在 3×3 九点上轮流布局，三子各就位后轮流沿线路走一步到相邻空点（横、竖、斜均可）。谁先让自己的三子连成一线（横 / 竖 / 斜）就获胜；无路可走则判负。"
        "tiaojing" -> "缺一边的「区」字棋盘，共 5 个棋位，双方各 2 子，分列上下两角。轮流沿线路走一步到相邻空点，把对方两子逼得无路可走（只能「跳井」）即获胜。先手第一步不能把对方一步憋死。"
        "xiefang" -> "大正方形内接一个斜放的菱形，共 13 个棋位，双方各 5 子。轮流沿线走一步到相邻空点，不能吃子。把对方全部棋子堵死、无路可走即获胜。"
        "horn" -> "牛角形棋盘（十三太保）13 个棋位：尖顶 1 点，往下 6 层每层左右 2 点。玩家执 2 白子、电脑执 1 黑子先行。白子只能往牛角尖方向走（可平走，不能后退），把黑子逼到牛角尖、无路可走即胜；黑子冲到最底排即胜。"
        "alquerque" -> "5×5 共 25 个棋位（横竖斜都相连），双方各 12 子，中心空着开局。棋子走一步到相邻空点；跳过相邻敌子落到其正后方空位即可吃子，吃子强制、可以连吃并必须吃到底。吃光对方棋子或让对方无子可动即胜。"
        "melon" -> "西瓜形圆盘 21 个棋位（中心 + 三环），双方各 6 子分列上下。轮流沿弧线或直线走一步到相邻空点；走完后对方「没气」（相邻点全被占）的整块棋子被提掉，和围棋的「气」一样。吃光对方棋子或让对方无子可动即胜。"
        else -> ""
    }

    fun tips(id: String): String = when (id) {
        "line3" -> "提示：先占中心；布局时别让对手同时威胁两条线。"
        "tiaojing" -> "提示：中心点是咽喉，但走进去之前先算清楚对方还有没有路。"
        "xiefang" -> "提示：边中点和中心连接最多，最难被围死；尽量把子赶到中线。"
        "horn" -> "提示：白子要一前一后交替夹逼，不要两子齐进；黑子则找缝隙钻到底排。"
        "alquerque" -> "提示：吃子是强制的——送一枚子做诱饵，可以逼对手跳进你的连吃陷阱。"
        "melon" -> "提示：多子相连气才长；走子前先数一数自己每块棋还剩几口气。"
        else -> ""
    }

    fun levelDesc(level: Int): String = when (level) {
        1 -> "入门：电脑随手走子，适合先熟悉规则。"
        2 -> "初级：会看一眼眼前的便宜，偶尔漏算。"
        3 -> "中级：能算两三步，懂得围堵和吃子。"
        4 -> "高级：算路较深，会设陷阱。"
        else -> "大师：全力计算，每一步都有目的。"
    }
}

class FolkController(val spec: FolkSpec, val level: Int, val lan: LanSession? = null) {
    val game = FolkGame(spec)
    private val rng = Random(System.nanoTime())

    /** 本地玩家所执一方：单机 = 0；联机房主 = 0，客机 = 1。 */
    val mySide: Int = if (lan == null) 0 else lan.mySide

    var state by mutableStateOf(game.initial())
    var selected by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var pending by mutableStateOf<List<FolkMove>>(emptyList())
    var lastFrom by mutableStateOf(-1)
    var lastTo by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var result by mutableStateOf<FolkResult?>(null)
    var notice by mutableStateOf("")
    var log by mutableStateOf(listOf<String>())
    var moveCount by mutableStateOf(0)
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var lastCaptures by mutableStateOf(IntArray(0))

    data class FolkResult(val winner: Int, val reason: String)

    private class Snap(val state: FolkState, val lastFrom: Int, val lastTo: Int, val logSize: Int, val moveCount: Int)

    private val undoStack = ArrayDeque<Snap>()

    val placing: Boolean
        get() = spec.kind == FolkKind.LINE3 && (state.p0 < 3 || state.p1 < 3)

    fun reset() {
        state = game.initial()
        selected = -1
        targets = IntArray(0)
        pending = emptyList()
        lastFrom = -1
        lastTo = -1
        thinking = false
        result = null
        notice = ""
        log = emptyList()
        moveCount = 0
        undoStack.clear()
        undoCount = 0
        aiRequest = 0
        lastCaptures = IntArray(0)
    }

    private fun pointName(p: Int): String = when (spec.kind) {
        FolkKind.HORN -> "第 ${p + 1} 点"
        else -> {
            val col = ('A' + (p % 5).coerceAtMost(25))
            val row = (p / 5 + 1)
            if (spec.kind == FolkKind.LINE3) "${'A' + (p % 3)}${p / 3 + 1}" else "$col$row"
        }
    }

    fun tap(p: Int) {
        if (thinking || result != null || state.turn != mySide) return
        if (p < 0) {
            selected = -1; targets = IntArray(0); pending = emptyList()
            return
        }
        // 走子/落点
        if (selected >= 0) {
            val hit = pending.filter { it.to == p }
            if (hit.isNotEmpty()) {
                commit(hit.first())
                return
            }
        }
        if (placing) {
            if (state.b[p] != 0) return
            val mv = game.moves(state).firstOrNull { it.to == p } ?: return
            commit(mv)
            return
        }
        if (state.b[p] == mySide + 1) {
            val mm = game.moves(state).filter { it.from == p }
            if (mm.isNotEmpty()) {
                selected = p
                pending = mm
                targets = mm.map { it.to }.distinct().toIntArray()
                Juice.tap()
            } else {
                selected = -1; pending = emptyList(); targets = IntArray(0)
                notice = "这枚棋子暂时走不了"
                Juice.invalid()
            }
            return
        }
        selected = -1
        targets = IntArray(0)
        pending = emptyList()
    }

    private fun commit(mv: FolkMove) {
        undoStack.addLast(Snap(state, lastFrom, lastTo, log.size, moveCount))
        undoCount = undoStack.size
        selected = -1
        targets = IntArray(0)
        pending = emptyList()
        var idx = -1
        if (lan != null) {
            idx = game.moves(state).indexOfFirst {
                it.from == mv.from && it.to == mv.to && it.steps.contentEquals(mv.steps) && it.caps.contentEquals(mv.caps)
            }
        }
        applyMove(mv, byPlayer = true)
        if (lan != null && idx >= 0 && result == null) lan.sendMove(idx)
    }

    /** 联机：接到对方着法（着法在当前合法着列表中的序号）。 */
    fun applyRemote(idx: Int) {
        if (result != null || state.turn == mySide) return
        val mv = game.moves(state).getOrNull(idx) ?: return
        applyMove(mv, byPlayer = false)
    }

    /** 联机：对方认输 / 离开。 */
    fun peerResigned(reason: String) {
        if (result == null) {
            result = FolkResult(mySide, reason)
            Juice.win()
        }
        notice = ""
    }

    private fun applyMove(mv: FolkMove, byPlayer: Boolean) {
        val before = state
        val next = game.apply(state, mv)
        val captured = mv.caps.filter { it >= 0 }.size
        if (captured > 0) Juice.capture() else Juice.place()
        lastCaptures = mv.caps.filter { it >= 0 }.toIntArray()
        state = next
        lastFrom = mv.from
        lastTo = mv.to
        moveCount++
        val who = if (lan != null) (if (before.turn == mySide) "你" else "对手") else (if (before.turn == 0) "你" else "电脑")
        val text = if (mv.from < 0) "$who 落子 ${pointName(mv.to)}"
        else "$who ${pointName(mv.from)}→${pointName(mv.to)}" + if (captured > 0) "（吃 $captured 子）" else ""
        log = (listOf(text) + log).take(24)
        notice = ""
        // 胜负
        val r = game.result(state)
        if (r != -1) {
            result = FolkResult(r, when (r) {
                0 -> "你获胜"
                1 -> "电脑获胜"
                else -> "平局"
            })
            notice = ""
            if (r == 0) Juice.win() else Juice.lose()
            return
        }
        // 长将/重复局面判和（由外层控制器检测）
        if (!byPlayer) return
        if (lan == null && state.turn == 1) aiRequest++
    }

    fun applyAiMove(mv: FolkMove) {
        if (result != null || state.turn != 1) return
        thinking = false
        applyMove(mv, byPlayer = false)
        if (result == null) {
            // 轮到玩家，清理提示
            notice = ""
        }
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        val s = undoStack.removeLast()
        undoCount = undoStack.size
        state = s.state
        lastFrom = s.lastFrom
        lastTo = s.lastTo
        log = log.take(s.logSize)
        moveCount = s.moveCount
        result = null
        notice = ""
        selected = -1
        targets = IntArray(0)
        pending = emptyList()
        lastCaptures = IntArray(0)
    }

    fun resign() {
        if (result == null) {
            if (lan != null) lan.sendResign()
            result = FolkResult(if (lan != null) 1 - mySide else 1, "你选择了认输")
            Juice.lose()
        }
        notice = ""
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }

    fun declareDraw(reason: String) {
        if (result == null) {
            result = FolkResult(2, reason)
            Juice.pass()
        }
    }
}

@Composable
fun FolkBoardView(
    spec: FolkSpec,
    state: FolkState,
    selected: Int,
    targets: IntArray,
    lastFrom: Int,
    lastTo: Int,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = remember { NativeText() }
    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, spec) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { pos ->
                        val g = FolkGeom(size.width.toFloat(), size.height.toFloat(), spec)
                        onTap(g.nearest(pos.x, pos.y))
                    }
                },
        ) {
            val g = FolkGeom(size.width, size.height, spec)
            drawFolkBoard(g, spec, state, selected, targets, lastFrom, lastTo, text)
        }
    }
}

private fun DrawScope.drawFolkBoard(
    g: FolkGeom, spec: FolkSpec, state: FolkState, selected: Int, targets: IntArray, lastFrom: Int, lastTo: Int, text: NativeText,
) {
    val u = g.unit
    val minX = spec.xs.minOrNull() ?: 0f
    val maxX = spec.xs.maxOrNull() ?: 1f
    val minY = spec.ys.minOrNull() ?: 0f
    val maxY = spec.ys.maxOrNull() ?: 1f
    val pad = g.pad
    val left = g.ox + minX * g.scale - pad
    val top = g.oy + minY * g.scale - pad
    val bw = (maxX - minX) * g.scale + pad * 2
    val bh = (maxY - minY) * g.scale + pad * 2
    val base = minOf((maxX - minX) * g.scale, (maxY - minY) * g.scale)
    val r0 = minOf(u * 0.34f, base * 0.115f)      // 棋子半径（兼顾稀疏 / 密集棋盘）
    val corner = CornerRadius(minOf(u * 0.75f, base * 0.10f), minOf(u * 0.75f, base * 0.10f))
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFFDF4DE), Color(0xFFF3E3C2), Color(0xFFE9D3A8))),
        topLeft = Offset(left, top), size = Size(bw, bh), cornerRadius = corner,
    )
    drawRoundRect(
        color = Color(0xFF8B6D3E).copy(alpha = 0.55f),
        topLeft = Offset(left, top), size = Size(bw, bh), cornerRadius = corner,
        style = Stroke(minOf(u * 0.10f, r0 * 0.30f)),
    )
    if (spec.kind == FolkKind.MELON) {
        val cx = g.x(0); val cy = g.y(0)
        drawCircle(Color(0xFF8B6D3E).copy(alpha = 0.22f), g.scale * 0.175f, Offset(cx, cy), style = Stroke(r0 * 0.30f))
        drawCircle(Color(0xFF8B6D3E).copy(alpha = 0.18f), g.scale * 0.475f, Offset(cx, cy), style = Stroke(r0 * 0.35f))
    }
    // 连线
    val lineCol = Color(0xFF6B5230).copy(alpha = 0.65f)
    val lw = minOf(u * 0.14f, r0 * 0.42f)
    for (i in 0 until spec.n) {
        for (j in spec.adj[i]) {
            if (j <= i) continue
            drawLine(lineCol, Offset(g.x(i), g.y(i)), Offset(g.x(j), g.y(j)), lw)
        }
    }
    // 棋位
    for (i in 0 until spec.n) {
        drawCircle(Color(0xFF6B5230).copy(alpha = 0.8f), r0 * 0.34f, Offset(g.x(i), g.y(i)))
    }
    if (spec.kind == FolkKind.HORN) {
        text.draw(drawContext.canvas.nativeCanvas, "尖", g.x(0), g.y(0) - r0 * 1.5f, r0 * 0.95f, android.graphics.Color.argb(150, 120, 90, 50))
    }
    // 上一手
    if (lastFrom >= 0) drawCircle(Color(0xFFD9952B).copy(alpha = 0.85f), r0 * 1.25f, Offset(g.x(lastFrom), g.y(lastFrom)), style = Stroke(r0 * 0.2f))
    if (lastTo >= 0) drawCircle(Color(0xFFD9952B).copy(alpha = 0.95f), r0 * 1.45f, Offset(g.x(lastTo), g.y(lastTo)), style = Stroke(r0 * 0.24f))
    // 可落点
    for (t in targets) {
        if (state.b[t] == 0) drawCircle(Color(0xFF2F8F5B).copy(alpha = 0.8f), r0 * 0.55f, Offset(g.x(t), g.y(t)))
        else drawCircle(Color(0xFF2F8F5B), r0 * 1.45f, Offset(g.x(t), g.y(t)), style = Stroke(r0 * 0.26f))
    }
    // 棋子
    for (i in 0 until spec.n) {
        val v = state.b[i]
        if (v == 0) continue
        val cx = g.x(i); val cy = g.y(i)
        if (i == selected) drawCircle(Color(0xFF2F8F5B), r0 * 1.35f, Offset(cx, cy), style = Stroke(r0 * 0.26f))
        drawCircle(Color.Black.copy(alpha = 0.18f), r0, Offset(cx + r0 * 0.10f, cy + r0 * 0.14f))
        if (v == 1) {
            drawCircle(Color(0xFFD2482F), r0, Offset(cx, cy))
            drawCircle(Color(0xFFFFF3E6), r0 * 0.40f, Offset(cx, cy))
        } else {
            drawCircle(Color(0xFF2B3A55), r0, Offset(cx, cy))
            drawCircle(Color(0xFFE8EEF7), r0 * 0.40f, Offset(cx, cy))
        }
        drawCircle(Color.White.copy(alpha = 0.30f), r0 * 0.26f, Offset(cx - r0 * 0.36f, cy - r0 * 0.38f))
    }
}

/** 重复局面判和：连续出现 3 次同一局面（或 60 手无吃子）判和。 */
private fun positionKey(s: FolkState): String = s.b.joinToString("") + "|" + s.turn + "|" + s.p0 + "|" + s.p1

@Composable
fun FolkScreen(specId: String, level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val spec = remember(specId) { FolkSpecs.byId(specId) }
    val c = remember(specId, level, lan) { FolkController(spec, level, lan) }
    val accent = when (specId) {
        "line3" -> Color(0xFF0F766E)
        "tiaojing" -> Color(0xFF7A4E2A)
        "xiefang" -> Color(0xFF5B5BA8)
        "horn" -> Color(0xFF8C5A2B)
        "alquerque" -> Color(0xFFB0452F)
        else -> Color(0xFF2F6F5E)
    }

    BackHandler { onBack() }

    LanEventEffect(lan) { ev ->
        when (ev) {
            EVENT_RESIGN -> c.peerResigned("对方认输")
            EVENT_LEAVE -> c.peerResigned("对方离开了房间")
            EVENT_RESTART -> c.reset()
            else -> if (ev >= 0) c.applyRemote(ev)
        }
    }

    // 重复局面 / 长时间无进展判和
    var seen by remember(specId) { mutableStateOf(mapOf<String, Int>()) }
    var noProgress by remember(specId) { mutableStateOf(0) }
    LaunchedEffect(c.state) {
        val st = c.state
        if (c.result != null) return@LaunchedEffect
        val key = positionKey(st)
        val n = (seen[key] ?: 0) + 1
        seen = seen + (key to n)
        noProgress = if (c.lastCaptures.isNotEmpty() || st.ply < 2) 0 else noProgress + 1
        if (n >= 3) c.declareDraw("三次重复局面，判和")
        else if (noProgress >= 70 && spec.kind != FolkKind.LINE3) c.declareDraw("双方 70 手没有吃子，判和")
        else if (spec.kind == FolkKind.LINE3 && st.ply >= 80) c.declareDraw("长时间无胜负，判和")
    }

    LaunchedEffect(c.aiRequest) {
        if (lan != null || c.aiRequest == 0 || c.result != null) return@LaunchedEffect
        if (c.state.turn != 1) return@LaunchedEffect
        c.thinking = true
        val snapshot = c.state
        val mv = withContext(Dispatchers.Default) {
            delay(320)
            c.game.choose(snapshot, level, Random(System.nanoTime()))
        }
        c.thinking = false
        if (mv != null && c.result == null && c.state.turn == 1) c.applyAiMove(mv)
    }

    val res = c.result
    GameFrame(
        title = spec.name,
        subtitle = if (lan != null) "联机 · 对手 ${lan.peerName}"
        else "难度 ${levelLabel(level)} · ${when (spec.kind) {
            FolkKind.HORN -> "你执 2 白子，电脑执黑先行"
            FolkKind.LINE3 -> "你执红棋先行"
            else -> "你执红棋先行"
        }}",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFFFF6E6), Color(0xFFF7ECD8), Color(0xFFEBD9BC))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = when {
                        res.winner == 2 -> "对局结束 · 平局"
                        res.winner == c.mySide -> "对局结束 · 你获胜"
                        else -> "对局结束 · ${if (lan != null) "对手获胜" else "电脑获胜"}"
                    }
                }
                c.thinking -> { dotColor = Color(0xFF33302B); statusText = "电脑思考中…" }
                c.state.turn == c.mySide -> {
                    dotColor = Color(0xFFD2482F)
                    statusText = if (c.placing) "轮到你布局（第 ${if (c.mySide == 0) c.state.p0 else c.state.p1} / 3 子）" else "轮到你走子"
                }
                lan != null -> { dotColor = Color(0xFF2B3A55); statusText = if (c.placing) "等待对手布局…" else "等待对手走子…" }
                else -> { dotColor = Color(0xFF2B3A55); statusText = if (c.placing) "电脑布局中…" else "电脑走子中…" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            FolkBoardView(
                spec = spec,
                state = c.state,
                selected = c.selected,
                targets = c.targets,
                lastFrom = c.lastFrom,
                lastTo = c.lastTo,
                enabled = !c.thinking && res == null && c.state.turn == c.mySide,
                onTap = { c.tap(it) },
                modifier = m,
            )
        },
        info = {
            Text("规则 · 第 ${c.moveCount} 手", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(FolkInfo.rules(spec.id), fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
            Spacer(Modifier.height(6.dp))
            Text("难度说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(FolkInfo.levelDesc(level), fontSize = 12.5.sp, color = Palette.Ink, lineHeight = 19.sp)
            Spacer(Modifier.height(6.dp))
            Text(FolkInfo.tips(spec.id), fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
            if (c.log.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("着法记录", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                c.log.take(6).forEach { Text(it, fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp) }
            }
        },
        actions = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lan == null) {
                    SmallActionButton(
                        text = "悔棋", accent = accent, onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && res == null, modifier = Modifier.weight(1f),
                    )
                }
                SmallActionButton(
                    text = "认输", accent = accent, onClick = { c.resign() },
                    enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                )
                SmallActionButton(
                    text = if (lan != null) "新开一局" else "重新开始", accent = accent, onClick = { c.restart() },
                    modifier = Modifier.weight(1.2f), filled = true,
                )
            }
        },
        overlay = {
            if (res != null) {
                val isDraw = res.winner == 2
                val title = when {
                    isDraw -> "平局"
                    res.winner == c.mySide -> "你赢了！"
                    lan != null -> "惜败"
                    else -> "电脑获胜"
                }
                val msg = when {
                    isDraw -> res.reason
                    res.winner == c.mySide -> if (lan != null) "联机对战 · ${res.reason} · 对手：${lan.peerName}" else "漂亮！${spec.name}这一局你赢了。"
                    res.reason == "你选择了认输" -> "你选择了认输，再来一局吧。"
                    lan != null -> "联机对战 · ${res.reason} · 再来一局翻盘吧！"
                    else -> "电脑赢了这一局，再试一次吧。"
                }
                OverlayScrim {
                    ResultOverlay(visible = true, title = title, message = msg, accent = accent, onRestart = { c.restart() }, onHome = onBack)
                }
            }
        },
    )
}