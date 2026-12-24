package com.loomy.yiqu

import com.loomy.yiqu.net.Lan
import com.loomy.yiqu.net.LanHost
import com.loomy.yiqu.net.LanJoiner
import com.loomy.yiqu.net.LanSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 局域网联机协议的本机回环测试（不依赖真实 Wi-Fi）。 */
class LanLoopbackTest {

    @Test
    fun hostAndGuestExchangeMovesAndEvents() = runBlocking {
        val hostScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var hostSession: LanSession? = null
        val host = LanHost("测试房")
        host.start(hostScope, onConnected = { hostSession = it }, onError = { println("hostErr=$it") })
        delay(300)

        // 客机连接 127.0.0.1
        var guest: LanSession? = null
        val guestJob = launch(Dispatchers.IO) {
            guest = try {
                LanJoiner.connect("127.0.0.1", "测试客")
            } catch (e: Throwable) {
                println("connect failed: $e")
                null
            }
        }
        withTimeout(8000) { guestJob.join() }
        val g = guest
        assertNotNull("客机应能连上房主", g)

        // 房主侧会话由 accept 后回调，稍等
        var waited = 0
        while (hostSession == null && waited < 40) {
            delay(100)
            waited++
        }
        val h = hostSession
        assertNotNull("房主应收到会话", h)

        assertEquals(0, h!!.role)
        assertEquals(1, g!!.role)
        assertEquals(0, h.mySide)
        assertEquals(1, g.mySide)

        // 客机 → 房主：着法
        g.sendMove(0x1234)
        var got: Int? = null
        withTimeout(4000) {
            for (ev in h.incoming) { got = ev; break }
        }
        assertEquals(0x1234, got)

        // 房主 → 客机：着法与事件
        h.sendMove(77)
        h.sendRestart()
        h.sendResign()
        val list = ArrayList<Int>()
        withTimeout(4000) {
            for (ev in g.incoming) {
                list.add(ev)
                if (list.size == 3) break
            }
        }
        assertEquals(listOf(77, Lan.EVT_RESTART, Lan.EVT_RESIGN), list)

        // 客机断开 → 房主收到「离开」事件
        g.close()
        var left = 0
        withTimeout(4000) {
            for (ev in h.incoming) { left = ev; break }
        }
        assertEquals(Lan.EVT_LEAVE, left)

        host.stop()
        hostScope.cancel()
    }

    @Test
    fun localAddressesLookSane() {
        val addrs = Lan.localAddresses()
        assertTrue(addrs.all { it.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+")) })
    }
}