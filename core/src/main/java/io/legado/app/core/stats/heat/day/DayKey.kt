package io.legado.app.core.stats.heat.day

/**
 * 年月日三元组（不可变纯数据）。
 *
 * 为什么用三元组而不是日期串：区间判定、连续段、网格对齐都要逐字段与日序数比较，串解析是
 * 二次成本；日期串只在序列化出口（[serialize]）出现，内核内部一律走序数。
 *
 * 校验口径：月份 1..12、日落在当月天数内；非法日期构造即拒，避免脏日期流进连续段把打卡串搅乱。
 * 公历闰年规则自算：能被 4 整除且不能被 100 整除，或能被 400 整除；不引日期库、不读系统钟。
 *
 * @param year 公历年；构造只校验月日，不卡年份区间（[fromEpochDay] 对任意序数都可回算，
 *   极端毫秒也不抛异常）；[serialize] 假定四位年份，超出范围属调用方口径问题
 * @param month 月 1..12
 * @param day 日 1..当月天数
 */
data class DayKey(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<DayKey> {

    init {
        require(month in 1..12) { "月份越界：$month（应为 1..12）" }
        require(day in 1..daysInMonth(year, month)) { "日越界：$year-$month-$day" }
    }

    /** 距 1970-01-01 的日序数（含负序数，早年份同样可算）；星期、区间、迭代都以它为锚。 */
    fun toEpochDay(): Long =
        daysBeforeYear(year) + daysBeforeMonth(year, month) + (day - 1).toLong()

    /** 向后/向前推 n 天（n 可负）；反算走 [fromEpochDay]，不做月份内手算。 */
    fun plusDays(n: Long): DayKey = fromEpochDay(toEpochDay() + n)

    /** 另一日在本日之后多少天；之前返回负数。 */
    fun daysUntil(other: DayKey): Long = other.toEpochDay() - toEpochDay()

    fun isBefore(other: DayKey): Boolean = toEpochDay() < other.toEpochDay()

    fun isAfter(other: DayKey): Boolean = toEpochDay() > other.toEpochDay()

    /** 序列化成 `yyyyMMdd` 八位串；年月日不足两位补零。 */
    fun serialize(): String =
        "%04d%02d%02d".format(year, month, day)

    override fun compareTo(other: DayKey): Int = toEpochDay().compareTo(other.toEpochDay())

    companion object {

        /** 闰年判定：4 整除且 100 不整除，或 400 整除；与公历现行规则一致。 */
        fun isLeapYear(year: Int): Boolean = year % 400 == 0 || (year % 4 == 0 && year % 100 != 0)

        /** 当月天数；2 月按闰年给 29/28，其余月份天数表固定。 */
        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 0
        }

        /** 反解 `yyyyMMdd` 八位串；格式 / 字段非法返回 null，不抛异常给调用方（脏日期留痕由上层做）。 */
        fun parseOrNull(serial: String): DayKey? {
            if (serial.length != 8) return null
            if (!serial.all { it.isDigit() }) return null
            val year = serial.substring(0, 4).toIntOrNull() ?: return null
            val month = serial.substring(4, 6).toIntOrNull() ?: return null
            val day = serial.substring(6, 8).toIntOrNull() ?: return null
            return try {
                DayKey(year, month, day)
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        /** 由日序数反算日期；算法为先估年再按当年日序数步进月份，跨年/负序数均可回算。 */
        fun fromEpochDay(j: Long): DayKey {
            var year = 1970 + Math.floorDiv(j, 366L).toInt()
            while (daysBeforeYear(year + 1) <= j) year++
            while (daysBeforeYear(year) > j) year--
            val doy = j - daysBeforeYear(year)
            var month = 1
            var acc = 0L
            while (month <= 12) {
                val dm = daysInMonth(year, month).toLong()
                if (doy < acc + dm) break
                acc += dm
                month++
            }
            val d = (doy - acc + 1).toInt()
            return DayKey(year, month, d)
        }

        /** 1970 年之前满 y 年的闰年数；只供年序数累计用。 */
        private fun leapCount(a: Int, b: Int): Long {
            fun countLeap(y: Int): Long =
                if (y >= 0) y.toLong() / 4 - y / 100 + y / 400 else 0L
            return countLeap(b - 1) - countLeap(a - 1)
        }

        private fun daysBeforeYear(year: Int): Long =
            365L * (year - 1970) + leapCount(1970, year)

        private fun daysBeforeMonth(year: Int, month: Int): Long {
            var total = 0L
            for (m in 1 until month) total += daysInMonth(year, m)
            return total
        }
    }
}
