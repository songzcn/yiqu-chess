package com.loomy.yiqu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.loomy.yiqu.ui.go.GoScreen
import com.loomy.yiqu.ui.home.HomeScreen
import com.loomy.yiqu.ui.junqi.JunqiScreen
import com.loomy.yiqu.ui.theme.YiquTheme
import com.loomy.yiqu.ui.xiangqi.XiangqiScreen

/** 应用内路由。 */
sealed class Route {
    data object Home : Route()
    data class Xiangqi(val level: Int) : Route()
    data class Go(val size: Int, val level: Int, val playerBlack: Boolean) : Route()
    data class Junqi(val four: Boolean, val hidden: Boolean, val level: Int) : Route()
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
    YiquTheme {
        when (val r = route) {
            is Route.Home -> HomeScreen(
                onStartXiangqi = { level -> route = Route.Xiangqi(level) },
                onStartGo = { size, level, black -> route = Route.Go(size, level, black) },
                onStartJunqi = { four, hidden, level -> route = Route.Junqi(four, hidden, level) },
            )
            is Route.Xiangqi -> XiangqiScreen(level = r.level) { route = Route.Home }
            is Route.Go -> GoScreen(size = r.size, level = r.level, playerBlack = r.playerBlack) { route = Route.Home }
            is Route.Junqi -> JunqiScreen(four = r.four, hidden = r.hidden, level = r.level) { route = Route.Home }
        }
    }
}
