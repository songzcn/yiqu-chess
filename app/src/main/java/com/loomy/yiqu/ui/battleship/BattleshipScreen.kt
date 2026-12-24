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
import androidx.compose.material3.Text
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
import com.loomy.yiqu.ui.common.GameFrame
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

/** 一局海战棋的状态与流程控制。 */
class BattleshipController(val level: Int) {
    var game by mutableStateOf(BattleshipGame())
    var placing by mutableStateOf(true)
    var thinking by mutableStateOf(false)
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
        placing = true
        thinking = false
        result = null
        log = emptyList()
        notice = ""
        aiRequest = 0
        lastPlayerTarget = -1
        lastEnemyTarget = -1
        aiRemaining.clear()
        aiRemaining.addAll(BsRules.SHIP_SIZES.toList())
    }

    fun resign() {
        if (result == null && !placing) {
            result = BsResult(1, "你选择了认输")
            Juice.lose()
        }
    }
}

@Composable
fun BattleshipScreen(level: Int, onBack: () -> Unit) {
    val c = remember { BattleshipController(level) }
    val accent = Palette.Slate

    BackHandler { onBack() }

    LaunchedEffect(c.aiRequest) {
        if (c.aiRequest == 0 || c.result != null || c.placing) return@LaunchedEffect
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
        subtitle = "难度 ${levelName(level)} · 你方舰队随机布阵 · 先击沉对方 5 艘舰船者胜",
        accent = accent,
        onBack = onBack,
        background = Brush.verticalGradient(listOf(Color(0xFFEEF4F7), Color(0xFFDDEAF2), Color(0xFFC9DCE9))),
        status = {
            val dotColor: Color
            val statusText: String
            when {
                res != null -> {
                    dotColor = accent
                    statusText = if (res.winner == 0) "对局结束 · 你获胜" else if (res.winner == 1) "对局结束 · 电脑获胜" else "对局结束"
                }
                c.placing -> { dotColor = Palette.Gold; statusText = "布阵阶段 · 确认舰队位置后开始对战" }
                c.thinking -> { dotColor = Color(0xFF2E4356); statusText = "电脑瞄准中…" }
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
                            enabled = !c.placing && !c.thinking && res == null && c.game.winner == -1,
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
                    Text("敌方剩 $enemyLeft 艘 · 我方剩 $myLeft 艘", fontSize = 11.5.sp, color = Palette.Slate, fontWeight = FontWeight.SemiBold)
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
                Text("你已开火 ${c.game.playerShotCount} 发 · 电脑已开火 ${c.game.enemyShotCount} 发", fontSize = 12.sp, color = Palette.InkSoft)
                Spacer(Modifier.height(4.dp))
                Text("舰船：航母 5 格、战列舰 4 格、巡洋舰 3 格、潜艇 3 格、驱逐舰 2 格。电脑会根据命中位置推断你的舰船走向。", fontSize = 11.sp, color = Palette.InkSoft, lineHeight = 16.sp)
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
                        text = "重新开局", accent = accent, onClick = { c.reset() },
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
                    msg = "你以 ${c.game.playerShotCount} 发炮弹击沉敌方全部舰船（电脑用了 ${c.game.enemyShotCount} 发），拿下 ${levelName(level)} 难度。"
                    resAccent = accent
                } else {
                    title = "电脑获胜"
                    msg = if (res.reason == "你选择了认输") "你选择了认输，再来一局吧。" else "你的舰队被全部击沉（你开火 ${c.game.playerShotCount} 发，电脑 ${c.game.enemyShotCount} 发）。再试一次吧。"
                    resAccent = Color(0xFF3B5566)
                }
                OverlayScrim {
                    ResultOverlay(
                        visible = true, title = title, message = msg, accent = resAccent,
                        onRestart = { c.reset() }, onHome = onBack, restartText = "再来一局",
                    )
                }
            }
        },
    )
}