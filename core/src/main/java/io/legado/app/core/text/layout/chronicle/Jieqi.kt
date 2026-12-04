package io.legado.app.core.text.layout.chronicle

import kotlin.math.abs
import kotlin.math.floor

/** 定气求解残差容差：黄经差小于此值即判收敛，单位度。 */
private const val RESIDUAL_TOLERANCE = 0.01

/** 单次求解默认迭代上限；超限返当前最佳近似，不死循环、不抛异常。 */
private const val DEFAULT_MAX_ITERATIONS = 20

/** 太阳周年视运动平均角速度，度 / 日；牛顿步用它把黄经差折算成日序修正。 */
private const val SUN_RATE = 0.9856

/**
 * 公历日期结论。
 *
 * @property year 反解出的公历年。
 * @property month 月 1–12。
 * @property day 日 1–31。
 * @property yearCross 反解年份与请求年份不符（节气落到年界外侧）。
 */
data class CalendarDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val yearCross: Boolean,
)

/**
 * 定气求解结果。
 *
 * @property term 目标节气。
 * @property year 请求年份。
 * @property dayOfYear 最佳近似逐年日序（可为两日之间的小数）。
 * @property month 反解公历月。
 * @property day 反解公历日。
 * @property residual 最终黄经残差绝对值，单位度。
 * @property iterations 实际迭代步数。
 * @property converged 残差落入容差。
 * @property notConverged 达到迭代上限仍未收敛，返回的是当前最佳近似。
 * @property yearCross 结果年份与请求年份不符。
 * @property assumed 年份越出简化公式有效区间，沿用 Solar 同口径留痕。
 */
data class JieqiResult(
    val term: SolarTerm,
    val year: Int,
    val dayOfYear: Double,
    val month: Int,
    val day: Int,
    val residual: Double,
    val iterations: Int,
    val converged: Boolean,
    val notConverged: Boolean,
    val yearCross: Boolean,
    val assumed: Boolean,
)

/**
 * 由逐年日序反解公历月日（简化儒略日正逆换算）。
 *
 * 为什么走儒略日而不是月长累加：日序跨闰年、跨年月界时累加表要单独兜闰年；
 * JD 是连续整数轴，正逆算法天然处理年界回卷，yearCross 直接由反解年份比对得出。
 */
fun dateFor(year: Int, dayOfYear: Double): CalendarDate {
    val jd = civilToJd(year, 1, 1) + dayOfYear - 1.0
    val z = floor(jd + 0.5)
    val a = floor((z - 1867216.25) / 36524.25)
    val b = z + 1 + a - floor(a / 4)
    val c = b + 1524
    val dd = floor((c - 122.1) / 365.25)
    val ee = floor(365.25 * dd)
    val ff = floor((c - ee) / 30.6001)
    val day = (c - ee - floor(30.6001 * ff)).toInt()
    val month = (ff - 1 + if (ff > 13) 12 else 0).toInt()
    val resolvedYear = (dd - 4716 + if (month <= 2) 1 else 0).toInt()
    return CalendarDate(
        year = resolvedYear,
        month = month,
        day = day,
        yearCross = resolvedYear != year,
    )
}

/**
 * 定气求解：从节气黄经的近似日序起步，迭代逼近黄经差小于 [RESIDUAL_TOLERANCE] 的日序。
 *
 * @param year 请求公历年。
 * @param term 目标节气。
 * @param maxIterations 迭代上限，默认 [DEFAULT_MAX_ITERATIONS]；超限标 notConverged。
 */
fun solve(year: Int, term: SolarTerm, maxIterations: Int = DEFAULT_MAX_ITERATIONS): JieqiResult {
    val target = term.longitude
    var d = initialDay(target)
    var bestD = d
    var bestResid = circularDiff(longitudeAt(year, d), target)
    var iterations = 0

    while (iterations < maxIterations) {
        val resid = circularDiff(longitudeAt(year, d), target)
        if (abs(resid) < abs(bestResid)) {
            bestResid = resid
            bestD = d
        }
        if (abs(resid) < RESIDUAL_TOLERANCE) break
        d -= resid / SUN_RATE
        iterations += 1
    }

    val finalResid = abs(circularDiff(longitudeAt(year, bestD), target))
    val converged = finalResid < RESIDUAL_TOLERANCE
    val date = dateFor(year, bestD)
    val assumed = year < 1900 || year > 2100

    return JieqiResult(
        term = term,
        year = year,
        dayOfYear = bestD,
        month = date.month,
        day = date.day,
        residual = finalResid,
        iterations = iterations,
        converged = converged,
        notConverged = !converged,
        yearCross = date.yearCross,
        assumed = assumed,
    )
}

/** 黄经圆周差：把差值折到 (-180, 180]，跨过 0/360 分界时不产生跳变。 */
private fun circularDiff(actual: Double, target: Double): Double {
    var diff = (actual - target + 540.0) % 360.0
    if (diff < 0.0) diff += 360.0
    return diff - 180.0
}

/**
 * 节气黄经对应的近似日序初值：春分（0°）锚在 3 月 20 日前后，按周年角速度铺排；
 * 落在年界外的部分回卷到同年年初，避免冬末节气初值直接顶到下一年。
 */
private fun initialDay(target: Double): Double {
    var d = 79.6 + target / 360.0 * 365.25
    while (d > 366.0) d -= 365.25
    while (d < 1.0) d += 365.25
    return d
}

/** 公历月日转儒略日（Fliegel–Van Flandern 简化算法，只供 dateFor 正算一侧）。 */
private fun civilToJd(y: Int, m: Int, d: Int): Double {
    val a = (14 - m) / 12
    val yy = y + 4800 - a
    val mm = m + 12 * a - 3
    return (d + (153 * mm + 2) / 5 + 365 * yy + yy / 4 - yy / 100 + yy / 400 - 32045).toDouble()
}
