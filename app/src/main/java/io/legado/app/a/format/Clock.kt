package io.legado.app.a.format

/**
 * 相对时间格式化：刚刚 / x秒前 / x分钟前 / x小时前 / 昨天 / 日期。
 *
 * 非法口径：未来时间（[epochSecond] 晚于 [now]）标记 "future"，不抛异常；
 * 日期按 UTC 日历日换算，纯算术实现（Hinnant 公历日算法），不依赖平台日历 API。
 */
object Clock {

    private const val MINUTE = 60L
    private const val HOUR = 3600L
    private const val DAY = 86400L

    /**
     * 生成 [epochSecond] 相对 [now]（同为 epoch 秒）的描述。
     */
    fun relative(epochSecond: Long, now: Long): String {
        val diff = now - epochSecond
        if (diff < 0) return "future"
        if (diff < MINUTE) return if (diff == 0L) "刚刚" else "$diff 秒前"
        if (diff < HOUR) return "${diff / MINUTE} 分钟前"
        if (diff < DAY) return "${diff / HOUR} 小时前"
        val today = Math.floorDiv(now, DAY)
        val that = Math.floorDiv(epochSecond, DAY)
        if (today - that == 1L) return "昨天"
        return dateLabel(epochSecond)
    }

    /** epoch 秒 → UTC yyyy-MM-dd（Hinnant civil-from-days 算法）。 */
    fun dateLabel(epochSecond: Long): String {
        val z = Math.floorDiv(epochSecond, DAY) + 719468L
        val era = Math.floorDiv(z, 146097L)
        val doe = z - era * 146097L
        val yoe = Math.floorDiv(doe - doe / 1460L + doe / 36524L - doe / 146096L, 365L)
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = Math.floorDiv(5 * doy + 2L, 153L)
        val d = doy - Math.floorDiv(153L * mp + 2L, 5L) + 1L
        val m = mp + if (mp < 10L) 3L else -9L
        val year = y + if (m <= 2L) 1L else 0L
        return "%04d-%02d-%02d".format(year, m, d)
    }
}
