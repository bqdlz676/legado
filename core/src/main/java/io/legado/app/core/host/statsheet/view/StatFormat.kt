package io.legado.app.core.host.statsheet.view

import java.util.Locale

/**
 * 展示格式化：字数与时长渲染成视图可直接上屏的中文文案。
 *
 * 口径：
 * - 字数过万以「x.x万」展示（一位小数），不足万出纯数字；负数兜底 0；
 * - 时长纯中文「x时x分x秒」，禁出现 h / min / s 等字母单位；负数兜底 0；
 *   零值显示「0秒」；上级单位为零时下级单位照常显示。
 *
 * 纯度：纯字符串推导，不读钟、不碰 IO。
 */
object StatFormat {

    /** 字数格式化；负数兜底 0。 */
    fun count(chars: Int): String {
        val safe = chars.coerceAtLeast(0)
        if (safe >= 10_000) {
            val wan = safe / 10_000.0
            return String.format(Locale.ROOT, "%.1f万", wan)
        }
        return safe.toString()
    }

    /** 时长格式化（毫秒）；纯中文单位，负数兜底 0，零值为「0秒」。 */
    fun duration(durationMs: Long): String {
        val safe = durationMs.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        val parts = mutableListOf<String>()
        if (hours > 0L) parts += "${hours}时"
        if (minutes > 0L) parts += "${minutes}分"
        if (seconds > 0L || parts.isEmpty()) parts += "${seconds}秒"
        return parts.joinToString("")
    }
}
