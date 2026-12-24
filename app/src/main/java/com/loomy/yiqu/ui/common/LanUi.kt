package com.loomy.yiqu.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.loomy.yiqu.net.Lan
import com.loomy.yiqu.net.LanSession

/** 联机事件监听：对方着法（非负）或控制事件（Lan.EVT_*）。 */
@Composable
fun LanEventEffect(lan: LanSession?, onEvent: (Int) -> Unit) {
    LaunchedEffect(lan) {
        if (lan == null) return@LaunchedEffect
        for (ev in lan.incoming) onEvent(ev)
    }
}

/** 联机时的「对手」称呼。 */
fun peerLabel(lan: LanSession?): String = if (lan != null) "对手" else "电脑"

/** 认输 / 离开 / 重新开始等事件的通用判定。 */
fun isControlEvent(ev: Int): Boolean = ev < 0

val EVENT_RESIGN: Int get() = Lan.EVT_RESIGN
val EVENT_RESTART: Int get() = Lan.EVT_RESTART
val EVENT_LEAVE: Int get() = Lan.EVT_LEAVE