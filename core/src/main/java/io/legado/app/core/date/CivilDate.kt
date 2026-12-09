package io.legado.app.core.date

/**
 * 纯 JVM 公历日历算术件（禁 `java.time`、禁系统时钟、禁时区库）。
 *
 * 为什么自算：core 纯 JVM 闸不允许引用 `java.time.*`；日序 / 星期 / ISO 周键都是纯整数
 * 规则，用 proleptic Gregorian 的 Hinnant civil-from-days / days-from-civil 整数算法即可
 * 等价替换，负日序（1970 前）同样成立。所有时刻由入参给定，本件不取默认时区、不读系统钟。
 *
 * 口径：日序自 1970-01-01 起算（含负序）；星期 ISO 口径周一=1 … 周日=7；ISO 周键按
 * 周四所在年归属周序年，与 `WeekFields.ISO` 同口径。
 */
object CivilDate {

    /** 一日毫秒数；UTC 日界换算用。 */
    const val DAY_MS: Long = 86_400_000L

    /**
     * 公历年月日 → 距 1970-01-01 的日序（Hinnant days_from_civil，纯整数运算）。
     * 适用条件：任意 proleptic Gregorian 日期；不做闰年表硬编码。
     */
    fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = if (month <= 2) year - 1 else year
        val era = Math.floorDiv(y, 400)
        val yoe = (y - era * 400).toLong()
        val mp = if (month > 2) month - 3 else month + 9
        val doy = (153L * mp + 2L) / 5L + (day - 1)
        val doe = yoe * 365L + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    /**
     * 日序 → 公历年月日三元组（Hinnant civil_from_days，纯整数运算）。
     * 适用条件：日序在 proleptic Gregorian 可回算范围内；越界日期由调用方闸门拦截。
     */
    fun civilFromDays(epochDay: Long): Triple<Int, Int, Int> {
        val shifted = epochDay + 719468L
        val era = Math.floorDiv(shifted, 146097L)
        val doe = shifted - era * 146097L
        val yoe = Math.floorDiv(
            doe - Math.floorDiv(doe, 1460L) + Math.floorDiv(doe, 36524L) - Math.floorDiv(doe, 146096L),
            365L,
        )
        val year = (yoe + era * 400L).toInt()
        val doy = doe - (365L * yoe + Math.floorDiv(yoe, 4L) - Math.floorDiv(yoe, 100L))
        val mp = Math.floorDiv(5L * doy + 2L, 153L)
        val day = (doy - Math.floorDiv(153L * mp + 2L, 5L) + 1L).toInt()
        val month = (if (mp < 10L) mp + 3L else mp - 9L).toInt()
        val civilYear = if (month <= 2) year + 1 else year
        return Triple(civilYear, month, day)
    }

    /** 解析 `yyyy-MM-dd` ISO 日期串为日序；格式 / 字段非法返回 null，不抛异常穿透。 */
    fun parseIsoOrNull(raw: String?): Long? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length != 10 || trimmed[4] != '-' || trimmed[7] != '-') return null
        val year = trimmed.substring(0, 4).toIntOrNull() ?: return null
        val month = trimmed.substring(5, 7).toIntOrNull() ?: return null
        val day = trimmed.substring(8, 10).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        return if (isValidDay(year, month, day)) daysFromCivil(year, month, day) else null
    }

    /** 日序 → `yyyy-MM-dd` ISO 串；补足两位月日，供落库键与展示对照。 */
    fun formatIso(epochDay: Long): String {
        val (year, month, day) = civilFromDays(epochDay)
        return "%04d-%02d-%02d".format(year, month, day)
    }

    /** 星期 ISO 序号：周一=1 … 周日=7；1970-01-01 为周四（序号 4）。 */
    fun dayOfWeekIso(epochDay: Long): Int {
        val raw = Math.floorMod(epochDay + 3L, 7L)
        return (raw + 1L).toInt()
    }

    /**
     * ISO 周键：返回 `(周序年, 年内周序)`。周四所在年归属周序年，与 `WeekFields.ISO` 一致；
     * 以「含 1 月 4 日的那周」为第 1 周，周一为周首，负日序同样由 floorDiv 兜住。
     */
    fun isoWeekKey(epochDay: Long): Pair<Int, Int> {
        val weekday = dayOfWeekIso(epochDay)
        val thursday = epochDay + (4 - weekday).toLong()
        val (year, _, _) = civilFromDays(thursday)
        val jan4 = daysFromCivil(year, 1, 4)
        // 含 1/4 那周的周一；Jan4 星期序回退到同周周一。
        val mondayJan4 = jan4 - (dayOfWeekIso(jan4) - 1).toLong()
        val mondayWeek = thursday - 3L
        val week = Math.floorDiv(mondayWeek - mondayJan4, 7L) + 1
        return year to week.toInt()
    }

    /** 闰年判定：4 整除且 100 不整除，或 400 整除；与公历现行规则一致。 */
    fun isLeapYear(year: Int): Boolean =
        year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)

    /** 当月天数；月份越界返回 0，由调用方判非法。 */
    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 0
    }

    /** 字段组合是否为合法公历日期；解析口径闸门。 */
    private fun isValidDay(year: Int, month: Int, day: Int): Boolean =
        day in 1..daysInMonth(year, month)
}
