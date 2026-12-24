package com.loomy.yiqu.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

/**
 * 局域网 P2P 联机：同一 Wi-Fi 下两台手机直连，不经过任何服务器。
 * 房主（role = 0）开 TCP 端口等待，客机（role = 1）输入房主 IP 加入；
 * 行棋按「双方各自运行同一套确定性规则引擎」同步：每一手由行棋方把着法编号发给对方。
 * 事件编码：着法为非负整数；负数保留给控制事件（认输 / 重新开始 / 离开）。
 */
object Lan {
    const val PORT = 47800
    const val DISCOVERY_PORT = 47801
    const val EVT_RESIGN = -1
    const val EVT_RESTART = -2
    const val EVT_LEAVE = -3

    /** 已连接的会话，进入对局路由时由对局界面读取。 */
    @Volatile
    var session: LanSession? = null

    fun closeSession() {
        try {
            session?.close()
        } catch (_: Throwable) {
        }
        session = null
    }

    /** 本机的局域网 IPv4 地址（优先 192.168 / 10 / 172 内网段）。 */
    fun localAddresses(): List<String> {
        val out = ArrayList<String>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return out
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (addr is java.net.Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        out.add(addr.hostAddress ?: continue)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        // 常见的家用 Wi-Fi 段排在前面
        return out.distinct().sortedBy { if (it.startsWith("192.168.")) 0 else if (it.startsWith("10.")) 1 else 2 }
    }
}

/** 一条已建立（或正在建立）的联机通道。 */
class LanSession(
    /** 0 = 房主（执先方，侧 0）；1 = 客机（后手方，侧 1） */
    val role: Int,
    peerNameIn: String,
    private val socket: Socket,
    reader0: BufferedReader? = null,
    writer0: BufferedWriter? = null,
) {
    val mySide: Int get() = role
    var peerName: String = peerNameIn

    /** 收到的事件：非负为对方着法编号，负数为控制事件（EVT_*）。 */
    val incoming = Channel<Int>(Channel.UNLIMITED)

    private val writer = writer0 ?: BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
    private val outbox = java.util.concurrent.LinkedBlockingQueue<String>()
    @Volatile
    private var closed = false
    @Volatile
    var peerLeft: Boolean = false
        private set

    init {
        // 写线程：网络写入不能在主线程做（会抛 NetworkOnMainThreadException），统一排队由后台线程发送
        thread(name = "lan-write", isDaemon = true) {
            try {
                while (true) {
                    val line = outbox.take()
                    if (line === POISON) break
                    writer.write(line)
                    writer.write("\n")
                    writer.flush()
                }
            } catch (_: Throwable) {
            }
        }
        thread(name = "lan-read", isDaemon = true) {
            try {
                val reader = reader0 ?: BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("M|") -> line.substring(2).toIntOrNull()?.let { incoming.trySend(it) }
                        line == "R" -> incoming.trySend(Lan.EVT_RESIGN)
                        line == "N" -> incoming.trySend(Lan.EVT_RESTART)
                        line == "BYE" -> break
                    }
                }
            } catch (_: Throwable) {
            }
            // 连接断开：通知对局界面（对方离开）
            if (!closed) {
                peerLeft = true
                incoming.trySend(Lan.EVT_LEAVE)
            }
        }
    }

    private fun writeLine(line: String) {
        if (closed) return
        outbox.offer(line)
    }

    /** 发送一手着法编号给对面。 */
    fun sendMove(v: Int) = writeLine("M|$v")

    fun sendResign() = writeLine("R")
    fun sendRestart() = writeLine("N")

    fun close() {
        if (closed) return
        outbox.offer("BYE")
        outbox.offer(POISON)
        closed = true
        try {
            socket.close()
        } catch (_: Throwable) {
        }
        incoming.close()
    }

    private companion object {
        val POISON = String(CharArray(0))
    }
}

/** 房主端：开端口、等一位客机接入；同时用 UDP 广播让同一 Wi-Fi 的手机能自动发现房间。 */
class LanHost(private val roomName: String) {
    private var server: ServerSocket? = null
    private var job: Job? = null
    @Volatile
    private var beaconRunning = false

    val port: Int get() = server?.localPort ?: Lan.PORT

    fun start(scope: CoroutineScope, onConnected: (LanSession) -> Unit, onError: (String) -> Unit) {
        job = scope.launch(Dispatchers.IO) {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(Lan.PORT))
                server = ss
                startBeacon()
                ss.soTimeout = 0
                val sock = ss.accept()
                sock.tcpNoDelay = true
                stopBeacon()
                // 读取握手
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                val hello = reader.readLine()
                val peer = if (hello != null && hello.startsWith("HELLO|")) hello.substring(6) else "对手"
                val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                writer.write("WELCOME|$roomName\n")
                writer.flush()
                // 把已读的第一行之后的数据交回——简单起见，重建会话需要同一个 reader，
                // 这里直接让 LanSession 重新从 socket 流读取（握手行已消费，不影响后续）。
                val session = LanSession(0, peer.ifBlank { "对手" }, sock, reader, writer)
                try {
                    ss.close()
                } catch (_: Throwable) {
                }
                onConnected(session)
            } catch (e: Throwable) {
                stopBeacon()
                try {
                    ssClose()
                } catch (_: Throwable) {
                }
                if (e !is java.net.SocketException) onError(e.message ?: "无法开启房间")
            }
        }
    }

    private fun ssClose() {
        try {
            server?.close()
        } catch (_: Throwable) {
        }
    }

    private fun startBeacon() {
        beaconRunning = true
        thread(name = "lan-beacon", isDaemon = true) {
            var ds: DatagramSocket? = null
            try {
                ds = DatagramSocket()
                ds.broadcast = true
                val data = "YIQU-H|$roomName|${port}".toByteArray(Charsets.UTF_8)
                val target = InetAddress.getByName("255.255.255.255")
                while (beaconRunning) {
                    try {
                        ds.send(DatagramPacket(data, data.size, target, Lan.DISCOVERY_PORT))
                    } catch (_: Throwable) {
                    }
                    Thread.sleep(1200)
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    ds?.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun stopBeacon() {
        beaconRunning = false
    }

    fun stop() {
        stopBeacon()
        ssClose()
        job?.cancel()
    }
}

/** 客机端：扫描附近房间（UDP 监听），或直接连接指定 IP。 */
class LanJoiner {
    private var scanJob: Job? = null
    @Volatile
    private var scanning = false

    /** 扫描同一 Wi-Fi 下正在开房的设备。 */
    fun scan(scope: CoroutineScope, onFound: (name: String, ip: String) -> Unit) {
        scanning = true
        scanJob = scope.launch(Dispatchers.IO) {
            var ds: DatagramSocket? = null
            try {
                ds = DatagramSocket(null)
                ds.reuseAddress = true
                ds.broadcast = true
                ds.bind(InetSocketAddress(Lan.DISCOVERY_PORT))
                ds.soTimeout = 700
                val buf = ByteArray(256)
                while (scanning) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        ds.receive(pkt)
                        val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        if (text.startsWith("YIQU-H|")) {
                            val parts = text.split("|")
                            val name = parts.getOrNull(1) ?: "房间"
                            val ip = pkt.address?.hostAddress ?: continue
                            onFound(name, ip)
                        }
                    } catch (_: SocketTimeoutException) {
                    } catch (_: Throwable) {
                        break
                    }
                }
            } catch (_: Throwable) {
                // 某些网络环境不支持广播，界面仍可手动输入 IP
            } finally {
                try {
                    ds?.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun stopScan() {
        scanning = false
        scanJob?.cancel()
    }

    companion object {
        /** 连接到房主，返回会话；失败抛出异常（由界面显示友好提示）。 */
        fun connect(ipRaw: String, name: String, timeoutMs: Int = 5000): LanSession {
            val ip = ipRaw.trim().removePrefix("http://").trimEnd('/')
            val sock = Socket()
            sock.tcpNoDelay = true
            sock.connect(InetSocketAddress(ip, Lan.PORT), timeoutMs)
            sock.soTimeout = 8000
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            writer.write("HELLO|$name\n")
            writer.flush()
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val welcome = reader.readLine()
            sock.soTimeout = 0
            val hostName = if (welcome != null && welcome.startsWith("WELCOME|")) welcome.substring(8).ifBlank { "房主" } else "房主"
            if (welcome == null) {
                try {
                    sock.close()
                } catch (_: Throwable) {
                }
                throw IllegalStateException("对方已取消房间")
            }
            return LanSession(1, hostName, sock, reader, writer)
        }
    }
}