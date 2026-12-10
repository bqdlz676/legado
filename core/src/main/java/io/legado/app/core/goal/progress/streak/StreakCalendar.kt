package io.legado.app.core.goal.progress.streak


/**
 * 日历日换算纯工具：epoch 毫秒 + 时区偏移秒 → 本地日历日。
 *
 * 为什么不引 java.time：core 纯 JVM 禁平台时间包；日历推进只依赖 `nowMs` 与 `offsetSeconds` 入参，
 * 不读系统钟。跨月 / 跨年边界由「本地日序号」自然推进：日序号连续即相接，月份年份变化不影响相邻判定。
 */
object StreakCalendar {

    /** 一日毫秒数。 */
    const val DAY_MS: Long = 86_400_000L

    /**
     * 本地日序号：epoch 日界按本地偏移平移后取整。
     * 为什么先加偏移再取整：UTC 时刻落在本地凌晨前后时，归属日由偏移决定；偏移只改归属日，不改序差。
     */
    fun localDayIndex(nowMs: Long, offsetSeconds: Int): Long {
        val localMs = nowMs + offsetSeconds.toLong() * 1000L
        return Math.floorDiv(localMs, DAY_MS)
    }

    /**
     * 本地日历日键：`yyyyMMdd` 整数（如 20261207）。
     * 同一天同一入参恒同键；日键只作留痕标签，相邻判定回到日序号比较（日键跨月进位不可直接相减）。
     */
    fun localDayKey(nowMs: Long, offsetSeconds: Int): Long {
        val (year, month, day) = civilFromDayIndex(localDayIndex(nowMs, offsetSeconds))
        return year * 10000L + month * 100L + day
    }

    /** 两日序差：`b - a`；相邻自然日差 1，跨月 / 跨年同样差 1。 */
    fun dayDiff(a: Long, b: Long): Long = b - a

    /**
     * 由日键反推日序号：日键只记年月日，反推用 proleptic Gregorian 公历，与正算互逆。
     * 为什么需要反推：相邻判定要比较日序号，不能拿 `yyyyMMdd` 直接相减。
     */
    fun dayIndexOfKey(dayKey: Long): Long {
        val year = (dayKey / 10000L).toInt()
        val month = ((dayKey / 100L) % 100L).toInt()
        val day = (dayKey % 100L).toInt()
        return daysFromCivil(year, month, day)
    }

    /**
     * 某本地日 00:00 的 epoch 毫秒（按偏移秒还原）。
     * 为什么对外提供：调用侧（与测试）需要把指定日历日注入 `nowMs`；内核自身不读系统钟。
     */
    fun dayStartMs(year: Int, month: Int, day: Int, offsetSeconds: Int): Long {
        val index = daysFromCivil(year, month, day)
        return index * DAY_MS - offsetSeconds.toLong() * 1000L
    }

    /**
     * 公历日序号 → 年月日（proleptic Gregorian，Howard Hinnant 算法，无平台时间依赖）。
     * 为什么手写：禁 java.time；算法确定性强、可逐例回源断言。
     */
    private fun civilFromDayIndex(z: Long): Triple<Int, Int, Int> {
        val zz = z + 719468L
        val era = Math.floorDiv(zz, 146097L)
        val doe = zz - era * 146097L
        val yoe = Math.floorDiv(
            doe - Math.floorDiv(doe, 1460L) + Math.floorDiv(doe, 36524L) - Math.floorDiv(doe, 146096L),
            365L,
        )
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + Math.floorDiv(yoe, 4L) - Math.floorDiv(yoe, 100L))
        val mp = Math.floorDiv(5L * doy + 2L, 153L)
        val d = (doy - Math.floorDiv(153L * mp + 2L, 5L) + 1L).toInt()
        val m = (if (mp < 10L) mp + 3L else mp - 9L).toInt()
        val year = (if (m <= 2) y + 1L else y).toInt()
        return Triple(year, m, d)
    }

    /**
     * 年月日 → 公历日序号（[civilFromDayIndex] 的逆运算）。
     * 闰年与月长由算法内置规则处理，不依赖平台日历。
     */
    private fun daysFromCivil(yearIn: Int, month: Int, day: Int): Long {
        val y = (if (month <= 2) yearIn - 1 else yearIn).toLong()
        val era = Math.floorDiv(y, 400L)
        val yoe = y - era * 400L
        val mp = if (month > 2) month - 3 else month + 9
        val doy = Math.floorDiv(153L * mp + 2L, 5L) + day - 1L
        val doe = yoe * 365L + Math.floorDiv(yoe, 4L) - Math.floorDiv(yoe, 100L) + doy
        return era * 146097L + doe - 719468L
    }
}
