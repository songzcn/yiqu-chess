package com.loomy.yiqu

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.net.Lan
import com.loomy.yiqu.ui.battleship.BattleshipScreen
import com.loomy.yiqu.ui.checkers.CheckersScreen
import com.loomy.yiqu.ui.chess.ChessScreen
import com.loomy.yiqu.ui.dsq.DsqScreen
import com.loomy.yiqu.ui.go.GoScreen
import com.loomy.yiqu.ui.gomoku.GomokuScreen
import com.loomy.yiqu.ui.home.HomeScreen
import com.loomy.yiqu.ui.junqi.JunqiScreen
import com.loomy.yiqu.ui.lan.LanLobbyScreen
import com.loomy.yiqu.ui.shogi.ShogiScreen
import com.loomy.yiqu.ui.theme.YiquTheme
import com.loomy.yiqu.ui.tictactoe.TttScreen
import com.loomy.yiqu.ui.xiangqi.XiangqiScreen

/** 应用内路由。lan = true 表示本局是局域网联机（Lan.session 已连接）。 */
sealed class Route {
    data object Home : Route()
    data class LanLobby(val page: Int, val level: Int, val opt: Int) : Route()
    data class Xiangqi(val level: Int, val lan: Boolean = false) : Route()
    data class Go(val size: Int, val level: Int, val playerBlack: Boolean, val lan: Boolean = false) : Route()
    data class Junqi(val four: Boolean, val hidden: Boolean, val level: Int) : Route()
    data class Chess(val level: Int, val lan: Boolean = false) : Route()
    data class Shogi(val level: Int, val lan: Boolean = false) : Route()
    data class Dsq(val level: Int, val lan: Boolean = false) : Route()
    data class Checkers(val level: Int, val lan: Boolean = false) : Route()
    data class Battleship(val level: Int) : Route()
    data class Gomoku(val level: Int, val lan: Boolean = false) : Route()
    data class Ttt(val level: Int, val lan: Boolean = false) : Route()
}

/** 首页页码 → 对局路由。opt：围棋为棋盘规格序号，其余为 0。 */
fun routeForPage(page: Int, level: Int, opt: Int, lan: Boolean): Route = when (page) {
    0 -> Route.Xiangqi(level, lan)
    1 -> Route.Go(listOf(9, 13, 19)[opt.coerceIn(0, 2)], level, playerBlack = true, lan = lan)
    2 -> Route.Junqi(four = false, hidden = true, level = level)
    3 -> Route.Chess(level, lan)
    4 -> Route.Shogi(level, lan)
    5 -> Route.Dsq(level, lan)
    6 -> Route.Checkers(level, lan)
    7 -> Route.Battleship(level)
    8 -> Route.Gomoku(level, lan)
    else -> Route.Ttt(level, lan)
}

/** 首页各页名称（联机大厅标题用）。 */
val HOME_PAGES = listOf("中国象棋", "围棋", "军棋", "国际象棋", "日本将棋", "斗兽棋", "跳棋", "海战棋", "五子棋", "井字棋")

/** 支持局域网联机的页码。 */
val LAN_PAGES = setOf(0, 1, 3, 4, 5, 6, 8, 9)

fun homeAccent(page: Int): androidx.compose.ui.graphics.Color = when (page) {
    0 -> com.loomy.yiqu.ui.theme.Palette.Vermilion
    1 -> com.loomy.yiqu.ui.theme.Palette.Jade
    2 -> com.loomy.yiqu.ui.theme.Palette.Olive
    3 -> com.loomy.yiqu.ui.theme.Palette.Slate
    4 -> com.loomy.yiqu.ui.theme.Palette.VermilionDark
    5 -> androidx.compose.ui.graphics.Color(0xFF8C5A2B)
    6 -> androidx.compose.ui.graphics.Color(0xFF0F766E)
    7 -> androidx.compose.ui.graphics.Color(0xFF2F6F8E)
    8 -> androidx.compose.ui.graphics.Color(0xFF7A4E2A)
    else -> androidx.compose.ui.graphics.Color(0xFF6B4A8A)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        Juice.init(applicationContext)
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    var route by remember { mutableStateOf<Route>(Route.Home) }
    // 离开对局返回首页时，顺手断开联机连接
    val backHome: () -> Unit = {
        Lan.closeSession()
        route = Route.Home
    }
    // 手机：首页竖屏、对局横屏；平板（一加平板 2 Pro 等）与分屏模式：不锁方向，自由旋转
    val activity = LocalContext.current as? Activity
    LaunchedEffect(route is Route.Home || route is Route.LanLobby) {
        val ctx = activity ?: return@LaunchedEffect
        val tablet = ctx.resources.configuration.smallestScreenWidthDp >= 600
        val multiWindow = if (android.os.Build.VERSION.SDK_INT >= 24) ctx.isInMultiWindowMode else false
        ctx.requestedOrientation = when {
            tablet || multiWindow -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            route is Route.Home || route is Route.LanLobby -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }
    YiquTheme {
        when (val r = route) {
            is Route.Home -> HomeScreen(
                onLanStart = { page, level, opt -> if (page in LAN_PAGES) route = Route.LanLobby(page, level, opt) },
                onStartXiangqi = { level -> route = Route.Xiangqi(level) },
                onStartGo = { size, level, black -> route = Route.Go(size, level, black) },
                onStartJunqi = { four, hidden, level -> route = Route.Junqi(four, hidden, level) },
                onStartChess = { level -> route = Route.Chess(level) },
                onStartShogi = { level -> route = Route.Shogi(level) },
                onStartDsq = { level -> route = Route.Dsq(level) },
                onStartCheckers = { level -> route = Route.Checkers(level) },
                onStartBattleship = { level -> route = Route.Battleship(level) },
                onStartGomoku = { level -> route = Route.Gomoku(level) },
                onStartTtt = { level -> route = Route.Ttt(level) },
            )
            is Route.LanLobby -> LanLobbyScreen(
                gameName = HOME_PAGES.getOrElse(r.page) { "" },
                accent = homeAccent(r.page),
                onConnected = { session ->
                    route = routeForPage(r.page, r.level, r.opt, lan = true)
                },
                onBack = { route = Route.Home },
            )
            is Route.Xiangqi -> XiangqiScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Go -> GoScreen(size = r.size, level = r.level, playerBlack = r.playerBlack, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Junqi -> JunqiScreen(four = r.four, hidden = r.hidden, level = r.level) { backHome() }
            is Route.Chess -> ChessScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Shogi -> ShogiScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Dsq -> DsqScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Checkers -> CheckersScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Battleship -> BattleshipScreen(level = r.level) { backHome() }
            is Route.Gomoku -> GomokuScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Ttt -> TttScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
        }
    }
}