package com.loomy.yiqu.ui.junqi

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.junqi.JunqiAI
import com.loomy.yiqu.game.junqi.JunqiBattle
import com.loomy.yiqu.game.junqi.JunqiEvent
import com.loomy.yiqu.game.junqi.JunqiSetup
import com.loomy.yiqu.game.junqi.JunqiSpecs
import com.loomy.yiqu.game.junqi.JunqiState
import com.loomy.yiqu.game.junqi.JunqiType
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.EVENT_LEAVE
import com.loomy.yiqu.ui.common.EVENT_RESTART
import com.loomy.yiqu.ui.common.EVENT_RESIGN
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.LanEventEffect
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.random.Random

enum class JunqiPhase { SETUP, PLAY }

/** 一局军棋（2 人 / 4 人、明棋 / 暗棋）的状态与流程控制。 */
class JunqiController(val four: Boolean, val hidden: Boolean, val level: Int, val lan: LanSession? = null) {
    val spec = if (four) JunqiSpecs.four else JunqiSpecs.two
    val open = !hidden
    val playerSeat = if (lan == null) 0 else lan.mySide
    val seats = spec.seats
    /** 联机：双方布阵种子是否已同步（同步后直接进入对战）。 */
    var lanReady by mutableStateOf(lan == null)
    private val seeds = IntArray(2) { -1 }      // 联机布阵种子：seeds[座位]

    var phase by mutableStateOf(JunqiPhase.SETUP)
    var state by mutableStateOf(JunqiState(spec, open))
    var selectedFrom by mutableStateOf(-1)
    var targets by mutableStateOf(IntArray(0))
    var lastFrom by mutableStateOf(-1)
    var lastTo by mutableStateOf(-1)
    var thinking by mutableStateOf(false)
    var thinkingSeat by mutableStateOf(-1)
    var notice by mutableStateOf("")
    var log by mutableStateOf(listOf<String>())
    var aiRequest by mutableStateOf(0)
    var undoCount by mutableStateOf(0)
    var setupSelK by mutableStateOf(-1)
    var setupVariant by mutableIntStateOf(0)

    private val setups: Array<IntArray> = Array(seats) { IntArray(JunqiType.SEAT_SIZE) }
    val ais: Array<JunqiAI?> = Array(seats) { s -> if (s == playerSeat) null else JunqiAI(level, s) }
    private val undoStack = ArrayDeque<JunqiState>()
    private var rng = Random(System.nanoTime())

    init {
        if (lan == null) newLayouts()
    }

    // ---------------- 联机布阵同步 ----------------
    /** 房主：为两个座位各抽一个种子，广播给客机并立即开局。 */
    fun lanHostSync() {
        if (lan == null || lan.mySide != 0) return
        val s0 = 1 + rng.nextInt(499_000)
        val s1 = 1 + rng.nextInt(499_000)
        lan.sendMove(LAYOUT_BASE + s0)                 // 座位 0
        lan.sendMove(LAYOUT_BASE + 500_000 + s1)       // 座位 1
        seeds[0] = s0; seeds[1] = s1
        applySeeds()
    }

    /** 收到一个布阵种子（1_000_000 .. 1_999_999）。 */
    fun onSeedCode(code: Int) {
        if (lan == null || code < LAYOUT_BASE) return
        val v = code - LAYOUT_BASE
        val seat = if (v >= 500_000) 1 else 0
        val seed = v % 500_000
        if (seed <= 0) return
        seeds[seat] = seed
        if (seeds[0] > 0 && seeds[1] > 0 && !lanReady) applySeeds()
    }

    private fun applySeeds() {
        for (s in 0 until seats) setups[s] = JunqiSetup.randomLayout(spec, s, Random(seeds[s].toLong()))
        val st = JunqiState(spec, open)
        for (s in 0 until seats) st.setupSeat(s, setups[s])
        st.turn = 0
        state = st
        phase = JunqiPhase.PLAY
        lanReady = true
        selectedFrom = -1; targets = IntArray(0); lastFrom = -1; lastTo = -1
        notice = ""; log = emptyList()
    }

    /** 联机：对方认输 / 离开。 */
    fun peerEnded(reason: String) {
        if (state.winner != -1) return
        val next = state.clone()
        next.winner = playerSeat
        next.winReason = reason
        state = next
        Juice.win()
        selectedFrom = -1; targets = IntArray(0)
    }

    /** 联机：收到对方着法。 */
    fun applyRemote(mv: Int) {
        if (state.winner != -1 || phase != JunqiPhase.PLAY || state.turn == playerSeat) return
        if (!state.generateMoves(state.turn).contains(mv)) return
        applyAndLog(mv)
    }

    /** 联机：对方请求新开一局。 */
    fun onLanRestart() {
        if (lan == null) return
        lanReady = false
        seeds[0] = -1; seeds[1] = -1
        state = JunqiState(spec, open)
        phase = JunqiPhase.SETUP
        selectedFrom = -1; targets = IntArray(0); lastFrom = -1; lastTo = -1
        notice = ""; log = emptyList()
        if (lan.mySide == 0) lanHostSync()
    }

    fun restart() {
        if (lan != null) {
            lan.sendRestart()
            onLanRestart()
        } else {
            backToSetup()
        }
    }

    fun seatName(seat: Int): String = when {
        seat == playerSeat -> "我方"
        four && seat == 2 -> "对家"
        four && seat == 1 -> "东家"
        four && seat == 3 -> "西家"
        else -> "电脑"
    }

    private fun newLayouts() {
        for (s in 0 until seats) setups[s] = JunqiSetup.randomLayout(spec, s, rng)
        rebuildState()
    }

    private fun rebuildState() {
        val st = JunqiState(spec, open)
        for (s in 0 until seats) st.setupSeat(s, setups[s])
        st.turn = if (lan == null) playerSeat else 0
        state = st
    }

    fun setupPointOfSelected(): Int {
        val k = setupSelK
        return if (k in 0 until JunqiType.SEAT_SIZE) setups[playerSeat][k] else -1
    }

    fun randomizePlayerLayout() {
        setups[playerSeat] = JunqiSetup.randomLayout(spec, playerSeat, rng)
        rebuildState()
        setupSelK = -1
        notice = "已随机重新布阵"
    }

    fun recommendedPlayerLayout() {
        setups[playerSeat] = JunqiSetup.recommendedLayout(spec, playerSeat, setupVariant, rng)
        setupVariant++
        rebuildState()
        setupSelK = -1
        notice = "已套用推荐阵型 ${setupVariant % 3 + 1}"
    }

    fun tapSetup(p: Int) {
        val pid = state.pieceIdAt[p]
        if (pid < 0 || state.pOwner[pid] != playerSeat) {
            setupSelK = -1
            return
        }
        val k = pid - playerSeat * JunqiType.SEAT_SIZE
        if (setupSelK == -1) {
            Juice.tap()
            setupSelK = k
            notice = "已选中 ${JunqiType.NAMES[state.pType[pid]]}，再点另一枚己方棋子互换"
            return
        }
        if (setupSelK == k) {
            setupSelK = -1
            notice = ""
            return
        }
        if (JunqiSetup.canSwap(spec, playerSeat, setups[playerSeat], setupSelK, k)) {
            val tmp = setups[playerSeat][setupSelK]
            setups[playerSeat][setupSelK] = setups[playerSeat][k]
            setups[playerSeat][k] = tmp
            rebuildState()
            setupSelK = -1
            Juice.place()
            notice = "两枚棋子已互换位置"
        } else {
            setupSelK = -1
            notice = "不能互换：军旗必须在大本营、地雷只能在最后两排、炸弹不能放第一排"
        }
    }

    fun startBattle() {
        if (phase != JunqiPhase.SETUP) return
        rebuildState()
        phase = JunqiPhase.PLAY
        setupSelK = -1
        selectedFrom = -1
        targets = IntArray(0)
        lastFrom = -1
        lastTo = -1
        log = emptyList()
        notice = ""
        undoStack.clear()
        undoCount = 0
        Juice.pass()
        if (state.turn != playerSeat) aiRequest++
    }

    fun backToSetup() {
        phase = JunqiPhase.SETUP
        setupSelK = -1
        selectedFrom = -1
        targets = IntArray(0)
        lastFrom = -1
        lastTo = -1
        thinking = false
        notice = ""
        aiRequest = 0
        undoStack.clear()
        undoCount = 0
        newLayouts()
    }

    fun tapPlay(p: Int) {
        if (thinking || state.winner != -1 || phase != JunqiPhase.PLAY) return
        if (state.turn != playerSeat) return
        if (selectedFrom >= 0 && targets.contains(p)) {
            val mv = (selectedFrom shl 8) or p
            selectedFrom = -1
            targets = IntArray(0)
            if (state.generateMoves(playerSeat).contains(mv)) {
                undoStack.addLast(state.clone())
                undoCount = undoStack.size
                applyAndLog(mv)
                if (lan != null) { if (state.winner == -1) lan.sendMove(mv) }
                else if (state.winner == -1 && state.turn != playerSeat) aiRequest++
            }
            return
        }
        val pid = state.pieceIdAt[p]
        if (pid >= 0 && state.pOwner[pid] == playerSeat) {
            val moves = state.generateMoves(playerSeat)
            val t = ArrayList<Int>()
            for (mv in moves) if ((mv ushr 8) == p) t.add(mv and 255)
            if (t.isEmpty()) {
                Juice.invalid()
                selectedFrom = -1
                targets = IntArray(0)
                notice = "这枚棋子现在不能移动"
            } else {
                Juice.tap()
                selectedFrom = p
                targets = t.toIntArray()
                notice = ""
            }
        } else {
            selectedFrom = -1
            targets = IntArray(0)
        }
    }

    fun applyAndLog(mv: Int) {
        val next = state.clone()
        val ev = next.applyMove(mv)
        state = next
        lastFrom = ev.from
        lastTo = ev.to
        if (ev.outcome == -1) Juice.place() else Juice.capture()
        val msg = describeEvent(ev)
        if (msg != null) log = (listOf(msg) + log).take(8)
        if (state.winner != -1) {
            selectedFrom = -1
            targets = IntArray(0)
            when {
                state.winner == -2 -> Juice.pass()
                state.isAlly(state.winner, playerSeat) -> Juice.win()
                else -> Juice.lose()
            }
        }
    }

    private fun describeEvent(ev: JunqiEvent): String? {
        if (ev.outcome == -1) return null
        val aName = seatName(ev.attackerSeat) + JunqiType.NAMES[ev.attackerType]
        val dName = seatName(ev.defenderSeat) + JunqiType.NAMES[ev.defenderType]
        return when (ev.outcome) {
            JunqiBattle.FLAG_CAPTURED -> "$aName 夺得 $dName（军旗）！"
            JunqiBattle.ATTACKER_WINS -> "$aName 吃掉 $dName"
            JunqiBattle.DEFENDER_WINS -> "$aName 撞上 $dName，阵亡"
            else -> "$aName 与 $dName 同归于尽"
        }
    }

    fun undo() {
        if (lan != null || thinking || undoStack.isEmpty()) return
        state = undoStack.removeLast()
        undoCount = undoStack.size
        selectedFrom = -1
        targets = IntArray(0)
        notice = "已悔棋，回到你的回合"
    }

    fun resign() {
        if (state.winner != -1 || thinking) return
        if (lan != null) lan.sendResign()
        val next = state.clone()
        next.resign(playerSeat)
        state = next
        Juice.lose()
        selectedFrom = -1
        targets = IntArray(0)
    }

    companion object {
        const val LAYOUT_BASE = 1_000_000
    }
}

@Composable
fun JunqiScreen(four: Boolean, hidden: Boolean, level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(four, hidden, level, lan) { JunqiController(four, hidden, level, lan) }
    val accent = Palette.Olive

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        if (lan != null && lan.mySide == 0) c.lanHostSync()
    }

    LanEventEffect(lan) { ev ->
        when {
            ev >= JunqiController.LAYOUT_BASE -> c.onSeedCode(ev)
            ev == EVENT_RESIGN -> c.peerEnded("对方认输")
            ev == EVENT_LEAVE -> c.peerEnded("对方离开了房间")
            ev == EVENT_RESTART -> c.onLanRestart()
            ev >= 0 -> c.applyRemote(ev)
        }
    }

    LaunchedEffect(c.aiRequest) {
        if (lan != null || c.aiRequest == 0) return@LaunchedEffect
        while (true) {
            val s = c.state
            if (c.phase != JunqiPhase.PLAY || s.winner != -1) break
            if (s.turn == c.playerSeat) break
            val seat = s.turn
            val ai = c.ais[seat] ?: break
            c.thinking = true
            c.thinkingSeat = seat
            val snapshot = s.clone()
            val mv = withContext(Dispatchers.Default) {
                delay(420)
                ai.chooseMove(snapshot)
            }
            if (c.phase != JunqiPhase.PLAY || c.state.winner != -1 || c.state.turn != seat) {
                c.thinking = false
                break
            }
            c.thinking = false
            if (mv < 0) break
            if (!c.state.generateMoves(seat).contains(mv)) break
            c.applyAndLog(mv)
            yield()
        }
        c.thinking = false
        c.thinkingSeat = -1
    }

    val winner = c.state.winner
    GameFrame(
        title = "军棋",
        subtitle = if (lan != null) "联机 · 2 人陆战 · ${if (hidden) "暗棋" else "明棋"} · 对手 ${lan.peerName}"
        else "${if (four) "4 人四国" else "2 人陆战"} · ${if (hidden) "暗棋" else "明棋"} · 难度 ${levelName(level)}",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFF1EFE2), Color(0xFFE8E6D4), Color(0xFFDDDBC4))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                lan != null && !c.lanReady -> { dotColor = Palette.Gold; statusText = "正在同步双方布阵…" }
                lan == null && c.phase == JunqiPhase.SETUP -> { dotColor = Palette.Gold; statusText = "布阵阶段 · 点击两枚己方棋子可互换" }
                winner != -1 -> { dotColor = accent; statusText = "对局结束" }
                c.thinking -> { dotColor = seatColor(c.thinkingSeat.coerceAtLeast(1)); statusText = "${c.seatName(c.thinkingSeat)}思考中…" }
                c.state.turn == c.playerSeat -> { dotColor = seatColor(0); statusText = if (lan != null) "轮到你走棋（${if (c.playerSeat == 0) "红方" else "蓝方"}）" else "轮到你走棋（${if (four) "南家" else "红方"}）" }
                lan != null -> { dotColor = seatColor(c.state.turn); statusText = "等待对手走棋…" }
                else -> { dotColor = seatColor(c.state.turn); statusText = "轮到${c.seatName(c.state.turn)}走棋" }
            }
            StatusLine(dotColor, statusText)
        },
        board = { m ->
            JunqiBoardView(
                state = c.state,
                viewerSeat = c.playerSeat,
                rotated = lan != null && c.playerSeat == 1,
                selectedFrom = if (lan == null && c.phase == JunqiPhase.SETUP) c.setupPointOfSelected() else c.selectedFrom,
                targets = if (lan == null && c.phase == JunqiPhase.SETUP) IntArray(0) else c.targets,
                lastFrom = if (lan == null && c.phase == JunqiPhase.SETUP) -1 else c.lastFrom,
                lastTo = if (lan == null && c.phase == JunqiPhase.SETUP) -1 else c.lastTo,
                enabled = if (lan != null) (c.lanReady && !c.thinking && winner == -1 && c.state.turn == c.playerSeat)
                else (c.phase == JunqiPhase.SETUP || (!c.thinking && winner == -1 && c.state.turn == c.playerSeat)),
                onTapPoint = { p -> if (lan == null && c.phase == JunqiPhase.SETUP) c.tapSetup(p) else c.tapPlay(p) },
                modifier = m,
            )
        },
        info = {
            if (lan == null && c.phase == JunqiPhase.SETUP) {
                Text("布阵说明", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = c.notice.ifEmpty { "· 军旗必须放在大本营（方框）\n· 地雷只能放最后两排\n· 炸弹不能放第一排\n· 行营（圆圈）开局留空\n· 点击两枚己方棋子可互换位置" },
                    fontSize = 12.5.sp,
                    color = if (c.notice.isEmpty()) Palette.InkSoft else Palette.Ink,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
                Spacer(Modifier.height(8.dp))
                Text(
                    if (hidden) "暗棋：只看得到自己的棋子，碰子由裁判判定并公开身份。"
                    else "明棋：双方棋子全部可见，适合练走法与熟悉规则。",
                    fontSize = 11.5.sp,
                    color = Palette.InkSoft,
                    lineHeight = 17.sp,
                )
            } else {
                Text("战报", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                val logs = if (c.log.isEmpty()) listOf(if (c.thinking) "电脑正在思考…" else "点击己方棋子选中，再点落点走棋") else c.log
                logs.take(6).forEachIndexed { i, line ->
                    Text(
                        text = line,
                        fontSize = if (i == 0) 13.5.sp else 12.5.sp,
                        fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == 0) Palette.Ink else Palette.InkSoft,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                }
                if (c.selectedFrom >= 0) {
                    val pid = c.state.pieceIdAt[c.selectedFrom]
                    if (pid >= 0 && c.state.pOwner[pid] == c.playerSeat) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "已选：${JunqiType.NAMES[c.state.pType[pid]]}（点击红色圆点落子）",
                            fontSize = 12.sp,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (four) "行棋：公路一步一格，铁路直线任意格；只有工兵能在铁路拐弯；行营里的棋子不能被吃；进入大本营后不能再动。"
                    else "行棋：公路一步一格，铁路直线任意格；只有工兵能在铁路拐弯；行营里的棋子不能被吃；进入大本营后不能再动。",
                    fontSize = 11.sp,
                    color = Palette.InkSoft,
                    lineHeight = 16.sp,
                )
            }
        },
        actions = {
            if (lan != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallActionButton(
                        text = "认输", accent = accent, onClick = { c.resign() },
                        enabled = winner == -1 && !c.thinking && c.lanReady, modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = "新开一局", accent = accent, onClick = { c.restart() },
                        modifier = Modifier.weight(1.2f), filled = true,
                    )
                }
            } else if (c.phase == JunqiPhase.SETUP) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallActionButton(text = "随机布阵", accent = accent, onClick = { c.randomizePlayerLayout() }, modifier = Modifier.weight(1f))
                    SmallActionButton(text = "推荐阵型", accent = accent, onClick = { c.recommendedPlayerLayout() }, modifier = Modifier.weight(1f))
                    SmallActionButton(text = "开始对战", accent = accent, onClick = { c.startBattle() }, modifier = Modifier.weight(1.1f), filled = true)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallActionButton(
                        text = "悔棋",
                        accent = accent,
                        onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && winner == -1,
                        modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = "认输",
                        accent = accent,
                        onClick = { c.resign() },
                        enabled = winner == -1 && !c.thinking,
                        modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = "重新布阵",
                        accent = accent,
                        onClick = { c.backToSetup() },
                        modifier = Modifier.weight(1.1f),
                        filled = true,
                    )
                }
            }
        },
        overlay = {
            if (c.phase == JunqiPhase.PLAY && winner != -1) {
                val title: String
                val msg: String
                val resAccent: Color
                val myTeamWon = winner != -2 && c.state.isAlly(winner, c.playerSeat)
                when {
                    winner == -2 -> {
                        title = "和棋"
                        msg = c.state.winReason.ifEmpty { "双方长时间没有碰子，判为和棋。" }
                        resAccent = Palette.InkSoft
                    }
                    myTeamWon -> {
                        title = if (four) "你与对家获胜！" else "你赢了！"
                        msg = if (lan != null) "联机对战 · ${c.state.winReason} · 对手：${lan.peerName}"
                        else "获胜原因：${c.state.winReason}。" + if (four) "你（南家）与北家对家配合赢下四国对局。" else "恭喜战胜 ${levelName(level)} 难度的电脑。"
                        resAccent = accent
                    }
                    else -> {
                        title = if (lan != null) "惜败" else if (four) "对方获胜" else "电脑获胜"
                        msg = if (c.state.winReason == "你选择了认输" || c.state.winReason == "对方认输") "你选择了认输，再来一局吧。"
                        else if (lan != null) "联机对战 · ${c.state.winReason} · 再来一局翻盘吧！"
                        else "获胜原因：${c.state.winReason}。再摆一阵，找回场子吧。"
                        resAccent = Color(0xFF6B4A35)
                    }
                }
                OverlayScrim {
                    ResultOverlay(
                        visible = true,
                        title = title,
                        message = msg,
                        accent = resAccent,
                        onRestart = { if (lan != null) c.restart() else c.backToSetup() },
                        onHome = onBack,
                        restartText = if (lan != null) "新开一局" else "重新布阵再来",
                    )
                }
            }
        },
    )
}
