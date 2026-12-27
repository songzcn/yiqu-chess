package com.loomy.yiqu.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 极简 i18n：中文（默认）↔ English（`english = true`）。
 * UI 文案在显示层经过 [tr]：先查 [EnStrings.MAP]，再匹配 [EnStrings.TEMPLATES]（含占位符的句子）。
 * 这样所有硬编码中文的状态字符串、提示、日志无需改动即可整体切换语言。
 */
object I18n {
    private var _english by mutableStateOf(false)
    /** true = English UI；读它会触发 Compose 重组合，整屏即时切换。 */
    val english: Boolean get() = _english

    fun setEnglish(v: Boolean) {
        if (_english != v) _english = v
    }

    fun toggle(): Boolean {
        _english = !_english
        return _english
    }

    /** 把中文显示串翻成当前语言。 */
    fun tr(s: String): String {
        if (!english || s.isEmpty()) return s
        EnStrings.MAP[s]?.let { return it }
        for (t in EnStrings.TEMPLATES) {
            val m = t.regex.matchEntire(s) ?: continue
            val parts = t.enParts
            val sb = StringBuilder(parts[0])
            for (i in 1 until parts.size) {
                sb.append(tr(m.groupValues[i])).append(parts[i])
            }
            return sb.toString()
        }
        return s
    }
}