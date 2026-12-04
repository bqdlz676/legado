package io.legado.app.core.a2.astro2

/** 公历日期口径：日界以本地午夜为准，日内小数用 0.0–24.0 小时表达。 */
data class GregorianDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Double,
)

/**
 * 儒略日换算结果。标记外露：上层统计区分确认换算 / 越界兜底 / 输入不可信三类，静默兜底会让脏日期混入已确认历表。
 * @param julianDay 儒略日（UT 口径，正午起算）；invalid 时为 NaN；date 反推公历，正向为 null
 * @param clamped 月日越界被截到合法区间；invalid 输入不可信；assumed 残缺兜底待复核
 */
data class JulianResult(
    val julianDay: Double,
    val date: GregorianDate? = null,
    val clamped: Boolean,
    val invalid: Boolean,
    val assumed: Boolean,
)

/**
 * 儒略日 ↔ 公历互转（Fliegel–Van Flandern 整数日算法 + 小时小数）。
 * 本件只做日界与整日换算的对照口径，不摄动月球 / 行星位置；精度要求是同日不跨日、往返可复现。
 */
object JulianDayConverter {

    private const val YEAR_MIN: Int = -4713
    private const val YEAR_MAX: Int = 9999
    private const val DAY_MAX: Int = 31

    private fun isBadNumber(value: Double): Boolean = value.isNaN() || value.isInfinite()

    /** 公历 [year]/[month]/[day]、日内 [hour] 转儒略日；月日越界先夹紧，年份越界或非有限量判 invalid。 */
    fun toJulian(year: Int, month: Int, day: Int, hour: Double): JulianResult {
        val yearInvalid = year < YEAR_MIN || year > YEAR_MAX
        val numberInvalid = isBadNumber(hour)
        if (yearInvalid || numberInvalid) {
            return JulianResult(Double.NaN, clamped = false, invalid = true, assumed = false)
        }

        val monthClamped = month < 1 || month > 12
        val dayClamped = day < 1 || day > DAY_MAX
        val appliedMonth = month.coerceIn(1, 12)
        val appliedDay = day.coerceIn(1, DAY_MAX)

        val a = Math.floor((14 - appliedMonth) / 12.0).toInt()
        val y = year + 4800 - a
        val m = appliedMonth + 12 * a - 3
        val jdn = appliedDay + Math.floor((153 * m + 2) / 5.0).toInt() +
            365 * y + Math.floor(y / 4.0).toInt() -
            Math.floor(y / 100.0).toInt() + Math.floor(y / 400.0).toInt() - 32045
        val jd = jdn + (hour - 12.0) / 24.0

        return JulianResult(
            julianDay = jd,
            clamped = monthClamped || dayClamped,
            invalid = false,
            assumed = false,
        )
    }

    /** 儒略日 [jd] 反推公历；先取整日部分再折小时，非有限量日期为 null 并标 invalid。 */
    fun toGregorian(jd: Double): JulianResult {
        if (isBadNumber(jd)) {
            return JulianResult(Double.NaN, date = null, clamped = false, invalid = true, assumed = false)
        }

        val jdn = Math.floor(jd + 0.5).toLong()
        val f = jdn + 1401.0
        val e = Math.floor(4 * f / 146097.0)
        val g = f - Math.floor(146097 * e / 4.0)
        val h = Math.floor((4 * g + 3) / 1461.0)
        val l = g - Math.floor(1461 * h / 4.0)
        val n = Math.floor((153 * l + 2) / 5.0)
        val d = l - Math.floor((5 * n + 2) / 153.0)
        val m = n + 3 - 12 * Math.floor(n / 12.0)
        val y = 100 * e + h - 4800 + Math.floor(n / 12.0)

        // JDN 以正午为界：日内时刻 = (jd - jdn + 0.5) 折日分，再归到 [0,24)。
        val hour = (((jd - jdn + 0.5) % 1.0) + 1.0) % 1.0 * 24.0
        val date = GregorianDate(y.toInt(), m.toInt(), d.toInt(), hour)

        return JulianResult(
            julianDay = jd,
            date = date,
            clamped = false,
            invalid = false,
            assumed = date.year !in YEAR_MIN..YEAR_MAX,
        )
    }
}

/** 单条定气裁决结果：index 0–23（0 春分），longitudeDeg 归一 [0,360)；wrapped/assumed/invalid 三类痕迹外露。 */
data class SolarTerm(
    val index: Int,
    val name: String,
    val longitudeDeg: Double,
    val wrapped: Boolean,
    val assumed: Boolean,
    val invalid: Boolean,
)

/**
 * 太阳黄经 → 二十四定气对照。定气以黄经均分周天，每档 15°；二分二至是四季分界。本件只做档位归属，不推算交气时刻。
 */
object SolarTermCalendar {

    const val TERM_COUNT: Int = 24
    const val STEP_DEG: Double = 15.0

    /** 序号 0 起按黄经升序排列：0° 春分，依次到 345° 惊蛰。 */
    private val NAMES: Array<String> = arrayOf(
        "春分", "清明", "谷雨", "立夏", "小满", "芒种",
        "夏至", "小暑", "大暑", "立秋", "处暑", "白露",
        "秋分", "寒露", "霜降", "立冬", "小雪", "大雪",
        "冬至", "小寒", "大寒", "立春", "雨水", "惊蛰",
    )

    private fun wrap360(lambda: Double): Double = ((lambda % 360.0) + 360.0) % 360.0

    /** 由太阳黄经 [lambdaDeg] 裁决所属定气；非有限量标 invalid，越界先归一到 [0,360) 并标 wrapped。 */
    fun termOfLongitude(lambdaDeg: Double): SolarTerm {
        if (lambdaDeg.isNaN() || lambdaDeg.isInfinite()) {
            return SolarTerm(
                index = -1,
                name = "",
                longitudeDeg = Double.NaN,
                wrapped = false,
                assumed = false,
                invalid = true,
            )
        }

        val wrapped = lambdaDeg < 0.0 || lambdaDeg >= 360.0
        val normalized = wrap360(lambdaDeg)
        val index = Math.floor(normalized / STEP_DEG).toInt().coerceIn(0, TERM_COUNT - 1)
        return SolarTerm(
            index = index,
            name = NAMES[index],
            longitudeDeg = normalized,
            wrapped = wrapped,
            assumed = false,
            invalid = false,
        )
    }
}
