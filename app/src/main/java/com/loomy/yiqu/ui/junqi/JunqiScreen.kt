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
import androidx.compose.material3.Text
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
import com.loomy.yiqu.ui.common.GameTopBar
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
class JunqiController(val four: Boolean, val hidden: Boolean, val level: Int) {
    val spec = if (four) JunqiSpecs.four else JunqiSpecs.two
    val open = !hidden
    val playerSeat = 0
    val seats = spec.seats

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
        newLayouts()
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
        st.turn = playerSeat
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
                if (state.winner == -1 && state.turn != playerSeat) aiRequest++
            }
            return
        }
        val pid = state.pieceIdAt[p]
        if (pid >= 0 && state.pOwner[pid] == playerSeat) {
            val moves = state.generateMoves(playerSeat)
            val t = ArrayList<Int>()
            for (mv in moves) if ((mv ushr 8) == p) t.add(mv and 255)
            if (t.isEmpty()) {
                selectedFrom = -1
                targets = IntArray(0)
                notice = "这枚棋子现在不能移动"
            } else {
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
        val msg = describeEvent(ev)
        if (msg != null) log = (listOf(msg) + log).take(8)
        if (state.winner != -1) {
            selectedFrom = -1
            targets = IntArray(0)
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
        if (thinking || undoStack.isEmpty()) return
        state = undoStack.removeLast()
        undoCount = undoStack.size
        selectedFrom = -1
        targets = IntArray(0)
        notice = "已悔棋，回到你的回合"
    }

    fun resign() {
        if (state.winner != -1 || thinking) return
        val next = state.clone()
        next.resign(playerSeat)
        state = next
        selectedFrom = -1
        targets = IntArray(0)
    }
}

@Composable
fun JunqiScreen(four: Boolean, hidden: Boolean, level: Int, onBack: () -> Unit) {
    val c = remember(four, hidden, level) { JunqiController(four, hidden, level) }
    val accent = Palette.Olive
    val bgTop = Color(0xFFF1EFE2)
    val bgMid = Color(0xFFE8E6D4)
    val bgBottom = Color(0xFFDDDBC4)

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0) return@LaunchedEffect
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))
            .systemBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GameTopBar(
                title = "军棋",
                subtitle = "${if (four) "4 人四国" else "2 人陆战"} · ${if (hidden) "暗棋" else "明棋"} · 难度 ${levelName(level)}",
                accent = accent,
                onBack = onBack,
            )

            // 状态条
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val dotColor: Color
                val statusText: String
                when {
                    c.phase == JunqiPhase.SETUP -> { dotColor = Palette.Gold; statusText = "布阵阶段 · 点击两枚己方棋子可互换" }
                    c.state.winner != -1 -> { dotColor = accent; statusText = "对局结束" }
                    c.thinking -> { dotColor = seatColor(c.thinkingSeat.coerceAtLeast(1)); statusText = "${c.seatName(c.thinkingSeat)}思考中…" }
                    c.state.turn == c.playerSeat -> { dotColor = seatColor(0); statusText = "轮到你走棋（${if (four) "南家" else "红方"}）" }
                    else -> { dotColor = seatColor(c.state.turn); statusText = "轮到${c.seatName(c.state.turn)}走棋" }
                }
                Box(Modifier.size(9.dp).clip(CircleShape).background(dotColor))
                Spacer(Modifier.width(8.dp))
                Text(statusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink, maxLines = 1)
            }

            // 棋盘
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                JunqiBoardView(
                    state = c.state,
                    viewerSeat = c.playerSeat,
                    selectedFrom = if (c.phase == JunqiPhase.SETUP) c.setupPointOfSelected() else c.selectedFrom,
                    targets = if (c.phase == JunqiPhase.SETUP) IntArray(0) else c.targets,
                    lastFrom = if (c.phase == JunqiPhase.SETUP) -1 else c.lastFrom,
                    lastTo = if (c.phase == JunqiPhase.SETUP) -1 else c.lastTo,
                    enabled = c.phase == JunqiPhase.SETUP || (!c.thinking && c.state.winner == -1 && c.state.turn == c.playerSeat),
                    onTapPoint = { p -> if (c.phase == JunqiPhase.SETUP) c.tapSetup(p) else c.tapPlay(p) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 战报 / 提示面板
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Palette.Card.copy(alpha = 0.84f))
                    .border(1.dp, accent.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (c.phase == JunqiPhase.SETUP) {
                    Text(
                        text = c.notice.ifEmpty { "军旗须放在大本营；地雷只能放最后两排；炸弹不能放第一排；行营留空。" },
                        fontSize = 12.5.sp,
                        color = if (c.notice.isEmpty()) Palette.InkSoft else Palette.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 18.sp,
                    )
                } else {
                    val selName = if (c.selectedFrom >= 0) c.state.pieceIdAt[c.selectedFrom].let {
                        if (it >= 0 && c.state.pOwner[it] == c.playerSeat) "已选：${JunqiType.NAMES[c.state.pType[it]]}" else ""
                    } else ""
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("战报", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = c.log.firstOrNull() ?: (selName.ifEmpty { if (c.thinking) "电脑正在思考…" else "点击己方棋子选中，再点落点走棋" }),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Palette.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (c.log.size > 1) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = c.log.drop(1).take(2).joinToString("；"),
                            fontSize = 11.5.sp,
                            color = Palette.InkSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (selName.isNotEmpty() && c.log.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(selName, fontSize = 11.5.sp, color = Palette.InkSoft, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            // 操作栏
            if (c.phase == JunqiPhase.SETUP) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SmallActionButton(text = "随机布阵", accent = accent, onClick = { c.randomizePlayerLayout() }, modifier = Modifier.weight(1f))
                    SmallActionButton(text = "推荐阵型", accent = accent, onClick = { c.recommendedPlayerLayout() }, modifier = Modifier.weight(1f))
                    SmallActionButton(text = "开始对战", accent = accent, onClick = { c.startBattle() }, modifier = Modifier.weight(1f), filled = true)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SmallActionButton(
                        text = "悔棋",
                        accent = accent,
                        onClick = { c.undo() },
                        enabled = c.undoCount > 0 && !c.thinking && c.state.winner == -1,
                        modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = "认输",
                        accent = accent,
                        onClick = { c.resign() },
                        enabled = c.state.winner == -1 && !c.thinking,
                        modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = "重新布阵",
                        accent = accent,
                        onClick = { c.backToSetup() },
                        modifier = Modifier.weight(1f),
                        filled = true,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // 结果浮层
        val w = c.state.winner
        if (c.phase == JunqiPhase.PLAY && w != -1) {
            val title: String
            val msg: String
            val resAccent: Color
            val myTeamWon = w != -2 && c.state.isAlly(w, c.playerSeat)
            when {
                w == -2 -> {
                    title = "和棋"
                    msg = c.state.winReason.ifEmpty { "双方长时间没有碰子，判为和棋。" }
                    resAccent = Palette.InkSoft
                }
                myTeamWon -> {
                    title = if (four) "你与对家获胜！" else "你赢了！"
                    msg = "获胜原因：${c.state.winReason}。" + if (four) "你（南家）与北家对家配合赢下四国对局。" else "恭喜战胜 ${levelName(level)} 难度的电脑。"
                    resAccent = accent
                }
                else -> {
                    title = if (four) "对方获胜" else "电脑获胜"
                    msg = if (c.state.winReason == "对方认输") "你选择了认输，再来一局吧。"
                    else "获胜原因：${c.state.winReason}。再摆一阵，找回场子吧。"
                    resAccent = Color(0xFF6B4A35)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.padding(horizontal = 30.dp)) {
                    ResultOverlay(
                        visible = true,
                        title = title,
                        message = msg,
                        accent = resAccent,
                        onRestart = { c.backToSetup() },
                        onHome = onBack,
                        restartText = "重新布阵再来",
                    )
                }
            }
        }
    }
}