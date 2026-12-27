package com.loomy.yiqu.ui.lan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import com.loomy.yiqu.ui.common.YText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.loomy.yiqu.net.Lan
import com.loomy.yiqu.net.LanHost
import com.loomy.yiqu.net.LanJoiner
import com.loomy.yiqu.net.LanSession
import com.loomy.yiqu.ui.common.PillRow
import com.loomy.yiqu.ui.common.PrimaryActionButton
import com.loomy.yiqu.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 局域网联机大厅：创建房间（显示本机 IP，等待对方加入）或加入房间（自动扫描附近房间 + 手动输入 IP）。
 * 不经过任何服务器，同一 Wi-Fi 下两台设备直连。
 */
@Composable
fun LanLobbyScreen(
    gameName: String,
    accent: Color,
    onConnected: (LanSession) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    var mode by remember { mutableStateOf(0) } // 0 创建房间，1 加入房间
    var roomName by remember { mutableStateOf("棋友" + (1000..9999).random()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF3E2), Color(0xFFEAF6FF), Color(0xFFE6FBF3))))
            .systemBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Palette.Card)
                        .border(1.dp, Color(0xFFE2DDEF), CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) { Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.Ink) }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("局域网联机 · $gameName", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Palette.Ink)
                    Text("两台设备连同一个 Wi-Fi 就能对战，不需要互联网", fontSize = 11.5.sp, color = Palette.InkSoft)
                }
            }
            Spacer(Modifier.height(12.dp))
            PillRow(
                items = listOf("🏠 创建房间", "🔍 加入房间"),
                selectedIndex = mode,
                accent = accent,
                onSelect = { mode = it },
            )
            Spacer(Modifier.height(12.dp))
            if (mode == 0) {
                HostPanel(gameName, accent, roomName, onRename = { roomName = it }, onConnected = onConnected, onBack = onBack)
            } else {
                JoinPanel(gameName, accent, onConnected = onConnected)
            }
        }
    }
}

@Composable
private fun PanelCard(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Palette.Card)
            .border(1.5.dp, Color(0xFFE6E1F2), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) { content() }
}

@Composable
private fun HostPanel(
    gameName: String,
    accent: Color,
    roomName: String,
    onRename: (String) -> Unit,
    onConnected: (LanSession) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val host = remember { LanHost(roomName) }
    var addrs by remember { mutableStateOf(Lan.localAddresses()) }
    var error by remember { mutableStateOf("") }
    var dots by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        host.start(
            scope,
            onConnected = { s ->
                Lan.session = s
                onConnected(s)
            },
            onError = { error = it },
        )
        onDispose { host.stop() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            dots = (dots + 1) % 4
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("🚩 房间已开好，等对手加入", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = accent)
                Spacer(Modifier.height(8.dp))
                Text("房间号 / 昵称", fontSize = 11.sp, color = Palette.InkFaint)
                Text(roomName, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Palette.Ink, letterSpacing = 2.sp)
                Spacer(Modifier.height(10.dp))
                Text("把下面的地址告诉对手（在「加入房间」里输入）", fontSize = 11.5.sp, color = Palette.InkSoft)
                Spacer(Modifier.height(6.dp))
                if (addrs.isEmpty()) {
                    Text("没有检测到 Wi-Fi 局域网地址\n请确认已连接 Wi-Fi（或其中一台开热点）", fontSize = 12.5.sp, color = Palette.InkSoft, textAlign = TextAlign.Center)
                } else {
                    addrs.forEachIndexed { i, a ->
                        val main = i == 0
                        Box(
                            modifier = Modifier
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (main) accent.copy(alpha = 0.12f) else Palette.PaperDeep)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                a,
                                fontSize = if (main) 24.sp else 17.sp,
                                fontWeight = FontWeight.Black,
                                color = if (main) accent else Palette.InkSoft,
                                letterSpacing = 1.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("正在等待对手加入" + ".".repeat(dots), fontSize = 12.5.sp, color = accent, fontWeight = FontWeight.Bold)
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("房间出错：$error", fontSize = 12.sp, color = Color(0xFFD93D25))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Palette.PaperDeep)
                            .clickable { addrs = Lan.localAddresses() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text("🔄 重新检测地址", fontSize = 12.5.sp, color = Palette.InkSoft, fontWeight = FontWeight.SemiBold) }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Palette.PaperDeep)
                            .clickable {
                                onRename("棋友" + (1000..9999).random())
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text("🎲 换个昵称", fontSize = 12.5.sp, color = Palette.InkSoft, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        PanelCard {
            Column {
                Text("小提示", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent)
                Spacer(Modifier.height(4.dp))
                Text(
                    "· 两台设备必须连同一个 Wi-Fi（或一方开热点，另一方连上）\n" +
                        "· 若自动扫描找不到房间，就在这里把 IP 地址手敲给对方即可\n" +
                        "· 你用来创建房间，所以你先手（执先方）",
                    fontSize = 12.5.sp, color = Palette.InkSoft, lineHeight = 19.sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Palette.PaperDeep)
                .clickable { onBack() }
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) { Text("取消并返回", fontSize = 14.sp, color = Palette.InkSoft, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun JoinPanel(
    gameName: String,
    accent: Color,
    onConnected: (LanSession) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val joiner = remember { LanJoiner() }
    var found by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var ip by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        joiner.scan(scope) { name, hostIp ->
            scope.launch(Dispatchers.Main) {
                val key = name to hostIp
                if (!found.contains(key)) found = found + key
            }
        }
        onDispose { joiner.stopScan() }
    }

    fun tryJoin(target: String) {
        if (busy || target.isBlank()) return
        busy = true
        message = "正在连接 $target …"
        scope.launch {
            val s = withContext(Dispatchers.IO) {
                try {
                    LanJoiner.connect(target, "棋友" + (1000..9999).random())
                } catch (e: Throwable) {
                    null
                }
            }
            busy = false
            if (s != null) {
                joiner.stopScan()
                Lan.session = s
                onConnected(s)
            } else {
                message = "连接失败：请确认对方已开好房间、两台设备在同一个 Wi-Fi，地址没有输错"
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelCard {
            Column {
                Text("🔍 附近正在开房的设备", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent)
                Spacer(Modifier.height(6.dp))
                if (found.isEmpty()) {
                    Text("正在扫描同一 Wi-Fi 下的房间…（也可以手动输入地址）", fontSize = 12.5.sp, color = Palette.InkSoft)
                } else {
                    found.forEach { (name, hostIp) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.10f))
                                .clickable(enabled = !busy) { tryJoin(hostIp) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("📱", fontSize = 16.sp)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                                Text(hostIp, fontSize = 11.5.sp, color = Palette.InkSoft)
                            }
                            Text("加入 →", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent)
                        }
                    }
                }
            }
        }
        PanelCard {
            Column {
                Text("✏️ 手动输入房主地址", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent)
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Palette.PaperDeep)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                ) {
                    if (ip.isEmpty()) {
                        Text("例如 192.168.1.23", fontSize = 14.sp, color = Palette.InkFaint)
                    }
                    BasicTextField(
                        value = ip,
                        onValueChange = { v -> ip = v.filter { it.isDigit() || it == '.' }.take(15) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = Palette.Ink, fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                PrimaryActionButton(
                    text = if (busy) "连接中…" else "加 入 房 间",
                    accent = accent,
                    onClick = { tryJoin(ip.trim()) },
                    enabled = !busy && ip.isNotBlank(),
                )
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(message, fontSize = 12.sp, color = if (message.startsWith("连接失败")) Color(0xFFD93D25) else Palette.InkSoft)
                }
            }
        }
        PanelCard {
            Text(
                "加入后你执后手（${if (gameName == "围棋") "执白" else "后走"}）。对手的地址在对方「创建房间」页面上，是一串 192.168.x.x 这样的数字。",
                fontSize = 12.5.sp, color = Palette.InkSoft, lineHeight = 19.sp,
            )
        }
    }
}