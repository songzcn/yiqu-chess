package com.loomy.yiqu.ui.battleship

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loomy.yiqu.game.battleship.BattleshipAI
import com.loomy.yiqu.game.battleship.BattleshipGame
import com.loomy.yiqu.game.battleship.BsRules
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.EVENT_LEAVE
import com.loomy.yiqu.ui.common.EVENT_RESTART
import com.loomy.yiqu.ui.common.EVENT_RESIGN
import com.loomy.yiqu.ui.common.GameFrame
import com.loomy.yiqu.ui.common.LanEventEffect
import com.loomy.yiqu.ui.common.OverlayScrim
import com.loomy.yiqu.ui.common.ResultOverlay
import com.loomy.yiqu.ui.common.SmallActionButton
import com.loomy.yiqu.ui.common.StatusLine
import com.loomy.yiqu.ui.common.levelName
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun cellName(cell: Int): String = "" + ('A' + cell % 10) + (cell / 10 + 1)

/** 一局海战棋的状态与流程控制。联机时：各自随机布阵、轮流开火，开火方发坐标、被击方回执结果。 */
class BattleshipController(val level: Int, val lan: LanSession? = null) {
    var game by mutableStateOf(BattleshipGame())
    var placing by mutableStateOf(lan == null)
    var thinking by mutableStateOf(false)
    /** 联机：是否轮到我开火。 */
    var myTurn by mutableStateOf(lan == null || lan.mySide == 0)
    /** 联机：已开火、正在等对方回执。 */
    var awaitingResult by mutableStateOf(false)
    private var pendingShot = -1
    var result by mutableStateOf<BsResult?>(null)
    var log by mutableStateOf(listOf<String>())
    var notice by mutableStateOf("")
    var aiRequest by mutableStateOf(0)
    var lastPlayerTarget by mutableStateOf(-1)
    var lastEnemyTarget by mutableStateOf(-1)

    val ai = BattleshipAI(level)
    val aiRemaining = BsRules.SHIP_SIZES.toMutableList()

    data class BsResult(val winner: Int, val reason: String)

    fun rerollPlayerFleet() {
        if (!placing) return
        game.restart(rerollPlayerFleet = true)
        notice = ""
    }

    fun startBattle() {
        if (!placing) return
        Juice.pass()
        placing = false
        log = emptyList()
        notice = "点击敌方海域开火"
    }

    fun playerFire(cell: Int) {
        if (placing || thinking || result != null || game.winner != -1) return
        if (lan != null) {
            if (!myTurn || awaitingResult || cell !in 0 until BsRules.N) return
            if (game.playerShots[cell] != 0) {
                Juice.invalid()
                notice = "${cellName(cell)} 已经打过了，换一个格子"
                return
            }
            pendingShot = cell
            awaitingResult = true
            myTurn = false
            game.playerShotCount++
            lastPlayerTarget = cell
            Juice.place()
            val msg = "你向 ${cellName(cell)} 开火，等待回执…"
            log = (listOf(msg) + log).take(8)
            notice = msg
            lan.sendMove(SHOT_BASE + cell)
            return
        }
        val res = game.playerFire(cell)
        if (res.code == 0) {
            Juice.invalid()
            notice = "${cellName(cell)} 已经打过了，换一个格子"
            return
        }
        if (res.code == BsRules.HIT) Juice.capture() else Juice.place()
        lastPlayerTarget = cell
        val msg = when (res.code) {
            BsRules.MISS -> "你打 ${cellName(cell)}：未命中"
            BsRules.HIT -> "你打 ${cellName(cell)}：命中！"
            else -> "你打 ${cellName(cell)}：击沉敌方「${res.ship?.name}」！"
        }
        log = (listOf(msg) + log).take(8)
        notice = msg
        if (game.winner == 0) {
            result = BsResult(0, game.winReason)
            Juice.win()
            return
        }
        aiRequest++
    }

    /** 电脑开火（由协程回调）。 */
    fun applyEnemyShot(cell: Int) {
        if (result != null || cell < 0) return
        val res = game.enemyFire(cell)
        if (res.code == 0) return
        if (res.code == BsRules.HIT) Juice.capture() else Juice.place()
        lastEnemyTarget = cell
        val msg = when (res.code) {
            BsRules.MISS -> "电脑打 ${cellName(cell)}：未命中"
            BsRules.HIT -> "电脑打 ${cellName(cell)}：命中我方舰船"
            else -> {
                res.ship?.let { s -> aiRemaining.remove(s.size) }
                "电脑打 ${cellName(cell)}：我方「${res.ship?.name}」被击沉！"
            }
        }
        log = (listOf(msg) + log).take(8)
        notice = msg
        if (game.winner == 1) {
            result = BsResult(1, game.winReason)
            Juice.lose()
        }
    }

    fun reset() {
        game = BattleshipGame()
        placing = lan == null
        thinking = false
        result = null
        log = emptyList()
        notice = ""
        aiRequest = 0
        lastPlayerTarget = -1
        lastEnemyTarget = -1
        awaitingResult = false
        pendingShot = -1
        myTurn = lan == null || lan.mySide == 0
        aiRemaining.clear()
        aiRemaining.addAll(BsRules.SHIP_SIZES.toList())
    }

    fun restart() {
        lan?.sendRestart()
        reset()
    }

    // ---------------- 联机消息 ----------------
    /** 对方开火（2000 + cell）：打到我的舰队上，回执结果。 */
    fun applyRemoteShot(cell: Int) {
        if (lan == null || result != null || cell !in 0 until BsRules.N) return
        val res = game.enemyFire(cell)
        if (res.code == 0) return
        if (res.code == BsRules.HIT) Juice.capture() else Juice.place()
        lastEnemyTarget = cell
        val msg = when (res.code) {
            BsRules.MISS -> "对方打 ${cellName(cell)}：未命中"
            BsRules.HIT -> "对方打 ${cellName(cell)}：命中我方舰船"
            else -> "对方打 ${cellName(cell)}：我方「${res.ship?.name}」被击沉！"
        }
        log = (listOf(msg) + log).take(8)
        notice = msg
        val all = if (game.winner == 1) 1 else 0
        val shipIdx = if (res.code == BsRules.SUNK) game.playerFleet.ships.indexOf(res.ship).coerceAtLeast(0) else 0
        lan.sendMove(RESULT_BASE + res.code * 100 + shipIdx * 10 + all)
        if (res.code == BsRules.SUNK && res.ship != null) {
            for (c in res.ship.cells) lan.sendMove(SHIPCELL_BASE + c)
        }
        if (game.winner == 1) {
            result = BsResult(1, "我方舰船全部被击沉")
            Juice.lose()
            myTurn = false
        } else {
            myTurn = true   // 对方开完火，轮到我了
        }
    }

    /** 对方回执（3000 + code*100 + shipIdx*10 + allSunk）。 */
    fun applyRemoteResult(v: Int) {
        if (lan == null || result != null || !awaitingResult || pendingShot < 0) return
        val code = v / 100
        val shipIdx = (v % 100) / 10
        val all = v % 10
        val cell = pendingShot
        awaitingResult = false
        val msg = when (code) {
            BsRules.MISS -> { game.playerShots[cell] = BsRules.MISS; Juice.place(); "你打 ${cellName(cell)}：未命中" }
            BsRules.HIT -> { game.playerShots[cell] = BsRules.HIT; Juice.capture(); "你打 ${cellName(cell)}：命中！" }
            else -> {
                game.playerShots[cell] = BsRules.SUNK
                Juice.capture()
                "你打 ${cellName(cell)}：击沉敌方「${BsRules.SHIP_NAMES.getOrElse(shipIdx) { "舰船" }}」！"
            }
        }
        log = (listOf(msg) + log).take(8)
        notice = msg
        if (all == 1) {
            game.winner = 0
            game.winReason = "击沉对方全部舰船"
            result = BsResult(0, game.winReason)
            Juice.win()
        }
    }

    /** 对方补发被击沉舰船的各格（4000 + cell），整船标红。 */
    fun applyRemoteShipCell(cell: Int) {
        if (lan == null || cell !in 0 until BsRules.N) return
        game.playerShots[cell] = BsRules.SUNK
    }

    /** 联机：对方认输 / 离开。 */
    fun peerEnded(reason: String) {
        if (result == null) {
            result = BsResult(0, reason)
            Juice.win()
        }
        notice = ""
    }

    fun resign() {
        if (result == null && !placing) {
            if (lan != null) lan.sendResign()
            result = BsResult(1, "你选择了认输")
            Juice.lose()
        }
    }

    companion object {
        const val SHOT_BASE = 2000
        const val RESULT_BASE = 3000
        const val SHIPCELL_BASE = 4000
        const val SHOT_END = RESULT_BASE + 500     // 3000..3499 归 RESULT
    }
}

@Composable
fun BattleshipScreen(level: Int, lan: LanSession? = null, onBack: () -> Unit) {
    val c = remember(level, lan) { BattleshipController(level, lan) }
    val accent = Palette.Slate

    BackHandler { onBack() }

    LanEventEffect(lan) { ev ->
        when {
            ev >= BattleshipController.SHIPCELL_BASE -> c.applyRemoteShipCell(ev - BattleshipController.SHIPCELL_BASE)
            ev >= BattleshipController.RESULT_BASE -> c.applyRemoteResult(ev - BattleshipController.RESULT_BASE)
            ev >= BattleshipController.SHOT_BASE -> c.applyRemoteShot(ev - BattleshipController.SHOT_BASE)
            ev == EVENT_RESIGN -> c.peerEnded("对方认输")
            ev == EVENT_LEAVE -> c.peerEnded("对方离开了房间")
            ev == EVENT_RESTART -> c.reset()
        }
    }

    LaunchedEffect(c.aiRequest) {
        if (lan != null || c.aiRequest == 0 || c.result != null || c.placing) return@LaunchedEffect
        if (c.game.winner != -1) return@LaunchedEffect
        c.thinking = true
        val view = c.game.enemyShots.copyOf()
        val remaining = c.aiRemaining.toList()
        val target = withContext(Dispatchers.Default) {
            delay(460)
            c.ai.chooseTarget(view, remaining)
        }
        c.thinking = false
        if (c.result == null && !c.placing) c.applyEnemyShot(target)
    }

    val res = c.result
    GameFrame(
        title = "海战棋",
        subtitle = if (lan != null) "联机 · 对手 ${lan.peerName} · 轮流开火"
        else "难度 ${levelName(level)} · 你方舰队随机布阵 · 先击沉对方 5 艘舰船者胜",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFEEF4F7), Color(0xFFDDEAF2), Color(0xFFC9DCE9))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = if (res.winner == 0) "对局结束 · 你获胜" else if (lan != null) "对局结束 · 对手获胜" else "对局结束 · 电脑获胜"
                }
                c.placing -> { dotColor = Palette.Gold; statusText = "布阵阶段 · 确认舰队位置后开始对战" }
                c.thinking -> { dotColor = Color(0xFF2E4356); statusText = "电脑瞄准中…" }
                lan != null && c.awaitingResult -> { dotColor = Color(0xFF2F6F8E); statusText = "已开火 · 等待对方回执…" }
                lan != null && !c.myTurn -> { dotColor = Color(0xFF2F6F8E); statusText = "等待对手开火…" }
                else -> { dotColor = Color(0xFF2F6F8E); statusText = "轮到你开火" }
            }
            StatusLine(dotColor, statusText, if (res == null) c.notice else null)
        },
        board = { m ->
            Row(modifier = m, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Text(
                        text = if (c.placing) "敌方海域（布阵中，暂未开战）" else "敌方海域 · 点击开火",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (c.placing) Palette.InkFaint else Palette.Slate,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        BattleshipGrid(
                            markers = c.game.playerShots,
                            fleet = null,
                            enabled = !c.placing && !c.thinking && res == null && c.game.winner == -1 &&
                                (lan == null || (c.myTurn && !c.awaitingResult)),
                            highlight = c.lastPlayerTarget,
                            onTap = { c.playerFire(it) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Text(
                        text = "我方海域（你的 5 艘舰船）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Palette.Slate,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        BattleshipGrid(
                            markers = c.game.enemyShots,
                            fleet = c.game.playerFleet,
                            enabled = false,
                            highlight = c.lastEnemyTarget,
                            onTap = {},
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        },
        info = {
            if (c.placing) {
                Text("你的舰队", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                for (s in c.game.playerFleet.ships) {
                    Text("· ${s.name}（${s.size} 格）", fontSize = 13.sp, color = Palette.Ink, lineHeight = 20.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text("点「随机布阵」可以换一套阵型；满意后点「开始对战」。战斗中点击左侧敌方海域的格子开火，命中会标记橙色、击沉会整船变红。", fontSize = 11.5.sp, color = Palette.InkSoft, lineHeight = 17.sp)
            } else {
                val enemyLeft = c.game.enemyFleet.ships.count { !it.sunk }
                val myLeft = c.game.playerFleet.ships.count { !it.sunk }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("战报", fontSize = 11.sp, color = Palette.InkFaint, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Text(if (lan != null) "我方剩 $myLeft 艘" else "敌方剩 $enemyLeft 艘 · 我方剩 $myLeft 艘", fontSize = 11.5.sp, color = Palette.Slate, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(3.dp))
                if (c.log.isEmpty()) {
                    Text("点击敌方海域任意格子开火。", fontSize = 13.sp, color = Palette.InkSoft)
                } else {
                    c.log.take(4).forEachIndexed { i, line ->
                        Text(
                            text = line,
                            fontSize = if (i == 0) 13.5.sp else 12.5.sp,
                            fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (i == 0) Palette.Ink else Palette.InkSoft,
                            lineHeight = 19.sp,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.16f)))
                Spacer(Modifier.height(6.dp))
                Text("你已开火 ${c.game.playerShotCount} 发 · ${if (lan != null) "对手" else "电脑"}已开火 ${c.game.enemyShotCount} 发", fontSize = 12.sp, color = Palette.InkSoft)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (lan != null) "舰船：航母 5 格、战列舰 4 格、巡洋舰 3 格、潜艇 3 格、驱逐舰 2 格。你打一发、对方回一发，先击沉对方 5 艘舰船者胜。"
                    else "舰船：航母 5 格、战列舰 4 格、巡洋舰 3 格、潜艇 3 格、驱逐舰 2 格。电脑会根据命中位置推断你的舰船走向。",
                    fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp,
                )
            }
        },
        actions = {
            if (c.placing) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallActionButton(text = "随机布阵", accent = accent, onClick = { c.rerollPlayerFleet() }, modifier = Modifier.weight(1f))
                    SmallActionButton(text = "开始对战", accent = accent, onClick = { c.startBattle() }, modifier = Modifier.weight(1.2f), filled = true)
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallActionButton(
                        text = "认输", accent = accent, onClick = { c.resign() },
                        enabled = res == null && !c.thinking, modifier = Modifier.weight(1f),
                    )
                    SmallActionButton(
                        text = if (lan != null) "新开一局" else "重新开局", accent = accent, onClick = { c.restart() },
                        enabled = !c.thinking, modifier = Modifier.weight(1.2f), filled = true,
                    )
                }
            }
        },
        overlay = {
            if (res != null) {
                val title: String
                val msg: String
                val resAccent: Color
                if (res.winner == 0) {
                    title = "你赢了！"
                    msg = if (lan != null) "联机对战 · ${res.reason} · 对手：${lan.peerName}"
                    else "你以 ${c.game.playerShotCount} 发炮弹击沉敌方全部舰船（电脑用了 ${c.game.enemyShotCount} 发），拿下 ${levelName(level)} 难度。"
                    resAccent = accent
                } else {
                    title = if (lan != null) "惜败" else "电脑获胜"
                    msg = if (res.reason == "你选择了认输") "你选择了认输，再来一局吧。"
                    else if (lan != null) "联机对战 · ${res.reason} · 再来一局翻盘吧！"
                    else "你的舰队被全部击沉（你开火 ${c.game.playerShotCount} 发，电脑 ${c.game.enemyShotCount} 发）。再试一次吧。"
                    resAccent = Color(0xFF3B5566)
                }
                OverlayScrim {
                    ResultOverlay(
                        visible = true, title = title, message = msg, accent = resAccent,
                        onRestart = { c.restart() }, onHome = onBack, restartText = "再来一局",
                    )
                }
            }
        },
    )
}