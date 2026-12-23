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
import com.loomy.yiqu.ui.battleship.BattleshipScreen
import com.loomy.yiqu.ui.checkers.CheckersScreen
import com.loomy.yiqu.ui.chess.ChessScreen
import com.loomy.yiqu.ui.dsq.DsqScreen
import com.loomy.yiqu.ui.go.GoScreen
import com.loomy.yiqu.ui.gomoku.GomokuScreen
import com.loomy.yiqu.ui.home.HomeScreen
import com.loomy.yiqu.ui.junqi.JunqiScreen
import com.loomy.yiqu.ui.shogi.ShogiScreen
import com.loomy.yiqu.ui.theme.YiquTheme
import com.loomy.yiqu.ui.tictactoe.TttScreen
import com.loomy.yiqu.ui.xiangqi.XiangqiScreen

/** 应用内路由。 */
sealed class Route {
    data object Home : Route()
    data class Xiangqi(val level: Int) : Route()
    data class Go(val size: Int, val level: Int, val playerBlack: Boolean) : Route()
    data class Junqi(val four: Boolean, val hidden: Boolean, val level: Int) : Route()
    data class Chess(val level: Int) : Route()
    data class Shogi(val level: Int) : Route()
    data class Dsq(val level: Int) : Route()
    data class Checkers(val level: Int) : Route()
    data class Battleship(val level: Int) : Route()
    data class Gomoku(val level: Int) : Route()
    data class Ttt(val level: Int) : Route()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    var route by remember { mutableStateOf<Route>(Route.Home) }
    // 首页竖屏，进入对局自动横屏
    val activity = LocalContext.current as? Activity
    LaunchedEffect(route is Route.Home) {
        activity?.requestedOrientation =
            if (route is Route.Home) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }
    YiquTheme {
        when (val r = route) {
            is Route.Home -> HomeScreen(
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
            is Route.Xiangqi -> XiangqiScreen(level = r.level) { route = Route.Home }
            is Route.Go -> GoScreen(size = r.size, level = r.level, playerBlack = r.playerBlack) { route = Route.Home }
            is Route.Junqi -> JunqiScreen(four = r.four, hidden = r.hidden, level = r.level) { route = Route.Home }
            is Route.Chess -> ChessScreen(level = r.level) { route = Route.Home }
            is Route.Shogi -> ShogiScreen(level = r.level) { route = Route.Home }
            is Route.Dsq -> DsqScreen(level = r.level) { route = Route.Home }
            is Route.Checkers -> CheckersScreen(level = r.level) { route = Route.Home }
            is Route.Battleship -> BattleshipScreen(level = r.level) { route = Route.Home }
            is Route.Gomoku -> GomokuScreen(level = r.level) { route = Route.Home }
            is Route.Ttt -> TttScreen(level = r.level) { route = Route.Home }
        }
    }
}