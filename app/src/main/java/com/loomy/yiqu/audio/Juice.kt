package com.loomy.yiqu.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * 落子反馈：轻量音效（程序合成的 WAV，经 SoundPool 播放）+ 触感振动。
 * 完全离线，无需音频素材文件。
 */
object Juice {
    const val K_TAP = 0
    const val K_PLACE = 1
    const val K_CAPTURE = 2
    const val K_CHECK = 3
    const val K_WIN = 4
    const val K_LOSE = 5
    const val K_INVALID = 6
    const val K_PASS = 7
    private const val COUNT = 8

    /** 音效开关（界面可切换）。 */
    var soundOn by mutableStateOf(true)
    /** 振动开关。 */
    var hapticOn by mutableStateOf(true)

    private var pool: SoundPool? = null
    private val ids = IntArray(COUNT) { -1 }
    private var loaded = false
    private var vibrator: Vibrator? = null

    /** 在 Application/Activity 启动时调用一次。 */
    fun init(context: Context) {
        if (pool != null) return
        val app = context.applicationContext
        try {
            val dir = File(app.filesDir, "sfx_v1").apply { mkdirs() }
            val sp = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            sp.setOnLoadCompleteListener { _, _, status -> if (status == 0) loaded = true }
            pool = sp
            ids[K_TAP] = load(sp, dir, "tap", tone(1320f, 1320f, 0.045f, 0.42f, 32f))
            ids[K_PLACE] = load(sp, dir, "place", knock(430f, 0.085f, 0.75f))
            ids[K_CAPTURE] = load(sp, dir, "capture", knock(300f, 0.13f, 0.9f, sweep = 90f))
            ids[K_CHECK] = load(sp, dir, "check", mix(tone(880f, 880f, 0.09f, 0.5f, 22f), tone(1320f, 1320f, 0.11f, 0.45f, 20f), 0.09f))
            ids[K_WIN] = load(sp, dir, "win", mix(mix(tone(523f, 523f, 0.13f, 0.42f, 9f), tone(659f, 659f, 0.13f, 0.42f, 9f), 0.1f), mix(tone(784f, 784f, 0.13f, 0.42f, 9f), tone(1047f, 1047f, 0.30f, 0.45f, 7f), 0.1f), 0.2f))
            ids[K_LOSE] = load(sp, dir, "lose", mix(mix(tone(392f, 392f, 0.15f, 0.4f, 9f), tone(330f, 330f, 0.15f, 0.4f, 9f), 0.12f), tone(262f, 262f, 0.32f, 0.42f, 6f), 0.24f))
            ids[K_INVALID] = load(sp, dir, "invalid", tone(150f, 110f, 0.14f, 0.4f, 26f))
            ids[K_PASS] = load(sp, dir, "pass", tone(660f, 520f, 0.13f, 0.35f, 14f))
        } catch (t: Throwable) {
            pool = null
        }
        try {
            vibrator = if (Build.VERSION.SDK_INT >= 31) {
                val vm = app.getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (t: Throwable) {
            vibrator = null
        }
    }

    private fun load(sp: SoundPool, dir: File, name: String, pcm: ShortArray): Int {
        val f = File(dir, name + ".wav")
        if (!f.exists()) f.writeBytes(wav(pcm, 22050))
        return sp.load(f.absolutePath, 1)
    }

    // ---------- 播放 ----------

    fun tap() {
        play(K_TAP)
        vibrate(8, 70)
    }

    fun place() {
        play(K_PLACE)
        vibrate(18, 140)
    }

    fun capture() {
        play(K_CAPTURE)
        vibrate(34, 190)
    }

    /** 将军 / 打吃 / 王手 等提醒。 */
    fun alert() {
        play(K_CHECK)
        vibrate(40, 220)
    }

    fun pass() {
        play(K_PASS)
        vibrate(10, 90)
    }

    fun invalid() {
        play(K_INVALID)
        vibrate(12, 60)
    }

    /** 对局结果反馈：winner 为获胜一方的座位号，2 表示和棋。 */
    fun result(winner: Int, mySide: Int) {
        when {
            winner == 2 -> pass()
            winner == mySide -> win()
            else -> lose()
        }
    }

    fun win() {
        play(K_WIN)
        vibratePattern(longArrayOf(0, 40, 60, 90))
    }

    fun lose() {
        play(K_LOSE)
        vibratePattern(longArrayOf(0, 80, 80, 60))
    }

    private fun play(kind: Int) {
        if (!soundOn) return
        val sp = pool ?: return
        val id = ids[kind]
        if (id < 0) return
        try {
            sp.play(id, 0.85f, 0.85f, 1, 0, 1f)
        } catch (t: Throwable) {
        }
    }

    private fun vibrate(ms: Long, amp: Int) {
        if (!hapticOn) return
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(ms, amp.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (t: Throwable) {
        }
    }

    private fun vibratePattern(pattern: LongArray) {
        if (!hapticOn) return
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, -1)
            }
        } catch (t: Throwable) {
        }
    }

    // ---------- 波形合成 ----------

    private const val SR = 22050

    /** 扫频正弦 + 指数衰减：木鱼/按键类短音。 */
    private fun tone(f0: Float, f1: Float, dur: Float, amp: Float, decay: Float): ShortArray {
        val n = (dur * SR).toInt().coerceAtLeast(1)
        val out = ShortArray(n)
        var phase = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / SR
            val k = i.toFloat() / n
            val f = f0 + (f1 - f0) * k
            phase += 2f * Math.PI.toFloat() * f / SR
            val env = Math.exp((-decay * t).toDouble()).toFloat() * (1f - k * k)
            out[i] = (Math.sin(phase.toDouble()) * env * amp * Short.MAX_VALUE * 0.6f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /** 敲击声：正弦主体 + 极短噪声起音。 */
    private fun knock(freq: Float, dur: Float, amp: Float, sweep: Float = 0f): ShortArray {
        val n = (dur * SR).toInt()
        val out = ShortArray(n)
        val rnd = java.util.Random(42)
        var phase = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / SR
            val k = i.toFloat() / n
            val f = freq - sweep * k
            phase += 2f * Math.PI.toFloat() * f / SR
            val env = Math.exp((-38f * t).toDouble()).toFloat() * (1f - k * k)
            val body = Math.sin(phase.toDouble()).toFloat() * 0.8f + Math.sin(phase.toDouble() * 2.0).toFloat() * 0.25f
            val noise = if (i < 220) (rnd.nextFloat() - 0.5f) * 0.55f * (1f - i / 220f) else 0f
            out[i] = ((body * env + noise) * amp * Short.MAX_VALUE * 0.55f).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun mix(a: ShortArray, b: ShortArray, offsetSec: Float): ShortArray {
        val off = (offsetSec * SR).toInt()
        val n = maxOf(a.size, off + b.size)
        val out = ShortArray(n)
        for (i in 0 until n) {
            var v = 0
            if (i < a.size) v += a[i]
            if (i >= off && i - off < b.size) v += b[i - off]
            out[i] = v.coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun wav(pcm: ShortArray, sampleRate: Int): ByteArray {
        val dataLen = pcm.size * 2
        val out = java.nio.ByteBuffer.allocate(44 + dataLen).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray())
        out.putInt(36 + dataLen)
        out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray())
        out.putInt(16)
        out.putShort(1)
        out.putShort(1)
        out.putInt(sampleRate)
        out.putInt(sampleRate * 2)
        out.putShort(2)
        out.putShort(16)
        out.put("data".toByteArray())
        out.putInt(dataLen)
        for (v in pcm) out.putShort(v)
        return out.array()
    }
}