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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.loomy.yiqu.audio.Juice
import com.loomy.yiqu.i18n.I18n
import com.loomy.yiqu.net.Lan
import com.loomy.yiqu.ui.aero.AeroScreen
import com.loomy.yiqu.ui.backgammon.BackgammonScreen
import com.loomy.yiqu.ui.battleship.BattleshipScreen
import com.loomy.yiqu.ui.checkers.CheckersScreen
import com.loomy.yiqu.ui.chess.ChessScreen
import com.loomy.yiqu.ui.draughts.DraughtsScreen
import com.loomy.yiqu.ui.folk.FolkScreen
import com.loomy.yiqu.ui.frog.FrogScreen
import com.loomy.yiqu.ui.dsq.DsqScreen
import com.loomy.yiqu.ui.go.GoScreen
import com.loomy.yiqu.ui.gomoku.GomokuScreen
import com.loomy.yiqu.ui.home.HomeScreen
import com.loomy.yiqu.ui.junqi.JunqiScreen
import com.loomy.yiqu.ui.kalah.KalahScreen
import com.loomy.yiqu.ui.othello.OthelloScreen
import com.loomy.yiqu.ui.lan.LanLobbyScreen
import com.loomy.yiqu.ui.shogi.ShogiScreen
import com.loomy.yiqu.ui.theme.YiquTheme
import com.loomy.yiqu.ui.tictactoe.TttScreen
import com.loomy.yiqu.ui.witstorm.WitStormScreen
import com.loomy.yiqu.ui.xiangqi.XiangqiScreen

/** 应用内路由。lan = true 表示本局是局域网联机（Lan.session 已连接）。 */
sealed class Route {
    data object Home : Route()
    data class LanLobby(val page: Int, val level: Int, val opt: Int) : Route()
    data class Xiangqi(val level: Int, val lan: Boolean = false) : Route()
    data class Go(val size: Int, val level: Int, val playerBlack: Boolean, val lan: Boolean = false) : Route()
    data class Junqi(val four: Boolean, val hidden: Boolean, val level: Int, val lan: Boolean = false) : Route()
    data class Chess(val level: Int, val lan: Boolean = false) : Route()
    data class Shogi(val level: Int, val lan: Boolean = false) : Route()
    data class Dsq(val level: Int, val lan: Boolean = false) : Route()
    data class Checkers(val level: Int, val lan: Boolean = false) : Route()
    data class Battleship(val level: Int, val lan: Boolean = false) : Route()
    data class Gomoku(val level: Int, val lan: Boolean = false) : Route()
    data class Ttt(val level: Int, val lan: Boolean = false) : Route()
    /** 新增的 13 种棋（page = 首页页码 10..22）。 */
    data class NewGame(val page: Int, val level: Int, val lan: Boolean = false) : Route()
}

/** 首页页码 → 对局路由。opt：围棋为棋盘规格序号，其余为 0。 */
fun routeForPage(page: Int, level: Int, opt: Int, lan: Boolean): Route = when (page) {
    0 -> Route.Xiangqi(level, lan)
    1 -> Route.Go(listOf(9, 13, 19)[opt.coerceIn(0, 2)], level, playerBlack = true, lan = lan)
    // 军棋联机只开放 2 人陆战棋；opt = 1 表示暗棋，0 表示明棋
    2 -> Route.Junqi(four = false, hidden = opt != 0, level = level, lan = lan)
    3 -> Route.Chess(level, lan)
    4 -> Route.Shogi(level, lan)
    5 -> Route.Dsq(level, lan)
    6 -> Route.Checkers(level, lan)
    7 -> Route.Battleship(level, lan)
    8 -> Route.Gomoku(level, lan)
    9 -> Route.Ttt(level, lan)
    else -> Route.NewGame(page, level, lan)
}

val NEW_GAME_NAMES = listOf("黑白棋", "三子棋", "跳井游戏", "牛角棋", "斜方棋", "风暴棋", "西瓜棋", "奥雀雀棋", "双人跳棋", "播棋", "国际跳棋", "印度双陆棋", "飞行棋")

/** 首页各页名称（联机大厅标题用）。 */
val HOME_PAGES = listOf("中国象棋", "围棋", "军棋", "国际象棋", "日本将棋", "斗兽棋", "跳棋", "海战棋", "五子棋", "井字棋") + NEW_GAME_NAMES


/** 支持局域网联机的页码：全部 23 种棋。 */
val LAN_PAGES = (0..22).toSet()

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
        // 语言：优先用户上次在应用内选择的，否则跟随系统（非中文环境用 English）
        val sp = getSharedPreferences("yiqu_prefs", MODE_PRIVATE)
        val saved = sp.getString("lang", null)
        I18n.setEnglish(
            if (saved != null) saved == "en"
            else java.util.Locale.getDefault().language != "zh"
        )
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
    // 手机对局时进入沉浸模式（隐藏状态栏 / 导航条），把整块屏幕都留给棋盘；退出对局自动恢复。
    val config = LocalConfiguration.current
    val inGame = route !is Route.Home && route !is Route.LanLobby
    LaunchedEffect(inGame, config.orientation, config.screenWidthDp) {
        val ctx = activity ?: return@LaunchedEffect
        val phone = ctx.resources.configuration.smallestScreenWidthDp < 600
        val ctrl = WindowCompat.getInsetsController(ctx.window, ctx.window.decorView)
        if (inGame && phone) {
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctx.window.decorView.post { ctrl.hide(WindowInsetsCompat.Type.systemBars()) }
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
        }
    }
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
                onStartNew = { page, level -> route = Route.NewGame(page, level) },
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
            is Route.Junqi -> JunqiScreen(four = r.four, hidden = r.hidden, level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Chess -> ChessScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Shogi -> ShogiScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Dsq -> DsqScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Checkers -> CheckersScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Battleship -> BattleshipScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Gomoku -> GomokuScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.Ttt -> TttScreen(level = r.level, lan = if (r.lan) Lan.session else null) { backHome() }
            is Route.NewGame -> {
                val ln = if (r.lan) Lan.session else null
                when (r.page) {
                    10 -> OthelloScreen(level = r.level, lan = ln) { backHome() }
                    11 -> FolkScreen("line3", r.level, ln) { backHome() }
                    12 -> FolkScreen("tiaojing", r.level, ln) { backHome() }
                    13 -> FolkScreen("horn", r.level, ln) { backHome() }
                    14 -> FolkScreen("xiefang", r.level, ln) { backHome() }
                    15 -> WitStormScreen(r.level, ln) { backHome() }
                    16 -> FolkScreen("melon", r.level, ln) { backHome() }
                    17 -> FolkScreen("alquerque", r.level, ln) { backHome() }
                    18 -> FrogScreen(r.level, ln) { backHome() }
                    19 -> KalahScreen(r.level, ln) { backHome() }
                    20 -> DraughtsScreen(r.level, ln) { backHome() }
                    21 -> BackgammonScreen(r.level, ln) { backHome() }
                    else -> AeroScreen(r.level, ln) { backHome() }
                }
            }
        }
    }
}