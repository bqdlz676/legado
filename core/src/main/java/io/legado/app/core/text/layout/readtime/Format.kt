package io.legado.app.core.text.layout.readtime

import kotlin.math.roundToLong

/**
 * 时长人话化回执。
 *
 * @property text 落地文案；超 [Format.MAX_TEXT_LEN] 字截断到上限。
 * @property clamped 输入分钟 <0 或非有限，归 0 处理。
 * @property trimmed 原始文案超字数上限，已截断（卡片位窄，超长会撑破布局）。
 */
data class FormatResult(
    val text: String,
    val clamped: Boolean,
    val trimmed: Boolean,
)

/**
 * 分钟数转人话：不足 1 分钟 / X 分钟 / X 小时 Y 分 / X 天 Y 小时。
 *
 * 为什么截断到固定字数：阅读卡片横排位置有限，文案长度失控会把相邻信息挤掉；
 * 截断只动展示，估算分钟数仍在 [Remain] 回执里原样保留。
 */
object Format {

    /** 文案字数上限（按字符计）。 */
    const val MAX_TEXT_LEN: Int = 12

    private const val MINUTES_PER_HOUR: Long = 60L
    private const val MINUTES_PER_DAY: Long = 1440L

    /**
     * @return 人话化回执；负分钟归 0 标 clamped，超长标 trimmed。
     */
    fun format(minutes: Double): FormatResult {
        var clamped = false
        var m = minutes
        if (m < 0.0 || !m.isFinite()) {
            m = 0.0
            clamped = true
        }

        val text = render(m)
        val trimmed = text.length > MAX_TEXT_LEN
        val finalText = if (trimmed) text.take(MAX_TEXT_LEN) else text
        return FormatResult(text = finalText, clamped = clamped, trimmed = trimmed)
    }

    private fun render(m: Double): String {
        if (m <= 0.0) return "0 分钟"
        if (m < 1.0) return "不足 1 分钟"

        val total = m.roundToLong()
        if (total >= MINUTES_PER_DAY) {
            val days = total / MINUTES_PER_DAY
            val hours = (total % MINUTES_PER_DAY) / MINUTES_PER_HOUR
            return if (hours == 0L) "$days 天" else "$days 天 $hours 小时"
        }
        if (total >= MINUTES_PER_HOUR) {
            val hours = total / MINUTES_PER_HOUR
            val mins = total % MINUTES_PER_HOUR
            return if (mins == 0L) "$hours 小时" else "$hours 小时 $mins 分"
        }
        return "$total 分钟"
    }
}
