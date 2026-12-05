package io.legado.app.core.a2.epoch2

import java.time.LocalDate

/**
 * 纪元换算内核：儒略日数 JDN、POSIX 纪元秒、儒略 / 格里历切换点、精度与闰秒口径说明。
 *
 * 纯函数、不可变入参出参；不读系统时钟、不联网、不做 IO、不持线程、无可变全局。
 * 日序号口径：整数 JDN（正午起算的日编号）；一日 86400 秒，本层不内置闰秒表。
 */
object EpochKernel2 {

    /** 格里历切换点：1582-10-15（儒略历 1582-10-04 的次日为格里历 1582-10-15，中间跳过 10 日）。 */
    const val SWITCH_YEAR: Int = 1582
    const val SWITCH_MONTH: Int = 10
    const val SWITCH_DAY: Int = 15

    /** 1970-01-01 00:00:00Z 对应的 JDN。 */
    const val UNIX_EPOCH_JDN: Long = 2440588L

    /** 切换日 1582-10-15（格里历）对应的 JDN。 */
    const val SWITCH_JDN: Long = 2299161L

    private const val SECONDS_PER_DAY: Long = 86400L

    /**
     * 按历史采用口径判定历法：1582-10-15 及之后为 [CalendarStyle2.GREGORIAN]，之前为
     * [CalendarStyle2.JULIAN]。本层不做 proleptic 格里历回推；回推口径由 [jdnToGregorian] 标 ASSUMED。
     */
    fun classifyStyle(year: Int, month: Int, day: Int): CalendarStyle2 {
        val afterSwitch =
            year > SWITCH_YEAR ||
                (year == SWITCH_YEAR && month > SWITCH_MONTH) ||
                (year == SWITCH_YEAR && month == SWITCH_MONTH && day >= SWITCH_DAY)
        return if (afterSwitch) CalendarStyle2.GREGORIAN else CalendarStyle2.JULIAN
    }

    /** 闰年判定：格里历四百年一闰、百年不闰；儒略历四年一闰。 */
    fun isLeap(year: Int, style: CalendarStyle2): Boolean =
        when (style) {
            CalendarStyle2.GREGORIAN -> year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)
            CalendarStyle2.JULIAN -> year % 4 == 0
        }

    /** 当月天数；历法口径决定二月天数。 */
    fun daysInMonth(year: Int, month: Int, style: CalendarStyle2): Int {
        if (month == 2) return if (isLeap(year, style)) 29 else 28
        return when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            else -> 0
        }
    }

    /**
     * 解析并校验年月日。历法缺省时按 [classifyStyle] 推定。
     *
     * - 年份不在 1..9999、月份不在 1..12、日序号小于 1：标 [EpochMark2.INVALID]。
     * - 日序号超出当月天数：钳回当月末日，标 [EpochMark2.CLAMPED]。
     */
    fun parseDate(year: Int, month: Int, day: Int, style: CalendarStyle2? = null): DateYmd2 {
        val effectiveStyle = style ?: classifyStyle(year, month, day)
        if (year !in 1..9999 || month !in 1..12) {
            return DateYmd2(year, month, day, effectiveStyle, EpochMark2.INVALID)
        }
        if (day < 1) {
            return DateYmd2(year, month, day, effectiveStyle, EpochMark2.INVALID)
        }
        val dim = daysInMonth(year, month, effectiveStyle)
        if (day > dim) {
            return DateYmd2(year, month, dim, effectiveStyle, EpochMark2.CLAMPED)
        }
        return DateYmd2(year, month, day, effectiveStyle, EpochMark2.PLAIN)
    }

    /** 格里历 → JDN（Fliegel–van Flandern 公式）。 */
    fun gregorianJdn(year: Int, month: Int, day: Int): Long {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return (day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045).toLong()
    }

    /** 儒略历 → JDN（同公式去掉世纪修正项）。 */
    fun julianJdn(year: Int, month: Int, day: Int): Long {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return (day + (153 * m + 2) / 5 + 365 * y + y / 4 - 32083).toLong()
    }

    /**
     * 年月日 → JDN。INVALID 回执 JDN 回 0；CLAMPED 回执按钳回后的末日参与换算。
     */
    fun toJdn(date: DateYmd2): JdnStamp2 {
        if (date.mark == EpochMark2.INVALID) return JdnStamp2(0, date)
        val jdn = when (date.style) {
            CalendarStyle2.GREGORIAN -> gregorianJdn(date.year, date.month, date.day)
            CalendarStyle2.JULIAN -> julianJdn(date.year, date.month, date.day)
        }
        return JdnStamp2(jdn, date)
    }

    /**
     * JDN → 格里历年月日（proleptic 口径）。JDN 早于切换点时标 [EpochMark2.ASSUMED]，
     * 表示该格里历日期为历史采用前的外推结果。
     */
    fun jdnToGregorian(jdn: Long): DateYmd2 {
        val localDate = LocalDate.ofEpochDay(jdn - UNIX_EPOCH_JDN)
        val mark = if (jdn < SWITCH_JDN) EpochMark2.ASSUMED else EpochMark2.PLAIN
        return DateYmd2(
            year = localDate.year,
            month = localDate.monthValue,
            day = localDate.dayOfMonth,
            style = CalendarStyle2.GREGORIAN,
            mark = mark,
        )
    }

    /**
     * JDN + 当日时分秒 → POSIX 纪元秒。时分秒越界标 [EpochMark2.INVALID]，纪元秒回 0。
     * 口径：unix = (JDN - 2440588)·86400 + 当日秒数；不计闰秒。
     */
    fun unixSeconds(jdn: Long, hour: Int, minute: Int, second: Int): EpochStamp2 {
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) {
            return EpochStamp2(jdn, 0, EpochMark2.INVALID)
        }
        val dayOffset = (jdn - UNIX_EPOCH_JDN) * SECONDS_PER_DAY
        val withinDay = hour * 3600L + minute * 60L + second
        return EpochStamp2(jdn, dayOffset + withinDay, EpochMark2.PLAIN)
    }

    /** POSIX 纪元秒 → JDN；负秒按向下取整归日（跨日边界不向上进位）。 */
    fun unixToJdn(unixSeconds: Long): Long =
        UNIX_EPOCH_JDN + Math.floorDiv(unixSeconds, SECONDS_PER_DAY)

    /** 切换点回执：1582-10-15 格里历，PLAIN。 */
    fun switchPoint(): DateYmd2 =
        DateYmd2(SWITCH_YEAR, SWITCH_MONTH, SWITCH_DAY, CalendarStyle2.GREGORIAN, EpochMark2.PLAIN)

    /** 两日序差（绝对值）。 */
    fun daysBetween(a: Long, b: Long): Long = Math.abs(a - b)

    /**
     * 精度与闰秒说明（供上层展示 / 对账回源）：
     * 本内核按 86400 秒 / 日纯算，未内置闰秒表；纪元秒为 POSIX 口径，不计闰秒；
     * 历史上被跳过的 10 日（儒略 1582-10-04 次日直接为格里 1582-10-15）在两套公式间分别留痕。
     */
    fun leapSecondNote(): String =
        "按 86400 秒/日纯算；POSIX 纪元秒不计闰秒；儒略/格里两套 JDN 公式分别留痕，切换点 1582-10-15。"
}
