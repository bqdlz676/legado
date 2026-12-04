package io.legado.app.core.text.layout.chronicle

import kotlin.math.sin
import kotlin.math.toRadians

/**
 * 太阳视黄经（简化平黄经 + 中心差级数）。
 *
 * 为什么只取低阶级数：本层只服务节气分界（每 15° 一气），0.01° 量级残差足够判节；
 * 不做历书级交节时刻推算，故不引入章动、光行差高阶项与行星摄动。
 *
 * @property longitude 归一到 [0, 360) 的视黄经，单位度。
 * @property dayOfYear 钳界后的逐年日序（1–366）。
 * @property year 请求年份。
 * @property clamped 日序越界（<1 或 >366）被钳到边界。
 * @property assumed 年份落在简化公式有效区间（1900–2100）之外，仍给值但留痕。
 */
data class SolarLongitude(
    val longitude: Double,
    val dayOfYear: Int,
    val year: Int,
    val clamped: Boolean,
    val assumed: Boolean,
)

/** 简化公式有效年份区间；区间外不拒算，只打 assumed 留痕。 */
private const val YEAR_LOW = 1900
private const val YEAR_HIGH = 2100

/** 日序合法区间；平年 365、闰年 366，上界取 366 兜住闰年。 */
private const val DAY_LOW = 1
private const val DAY_HIGH = 366

/**
 * 按逐年日序与年份求太阳视黄经。
 *
 * @param year 公历年；越出 1900–2100 标 [SolarLongitude.assumed]。
 * @param dayOfYear 逐年日序；越界钳到 1 或 366 并标 [SolarLongitude.clamped]。
 */
fun solarLongitude(year: Int, dayOfYear: Int): SolarLongitude {
    val clamped = dayOfYear < DAY_LOW || dayOfYear > DAY_HIGH
    val effDay = dayOfYear.coerceIn(DAY_LOW, DAY_HIGH)
    val assumed = year < YEAR_LOW || year > YEAR_HIGH
    return SolarLongitude(
        longitude = longitudeAt(year, effDay.toDouble()),
        dayOfYear = effDay,
        year = year,
        clamped = clamped,
        assumed = assumed,
    )
}

/**
 * 连续日序上的黄经求值，供定气迭代二分 / 牛顿步复用；不做钳界与留痕。
 *
 * 为什么日序用 Double：求解过程在两日之间细化步长，整数日序会把迭代卡死在网格上。
 */
internal fun longitudeAt(year: Int, dayOfYear: Double): Double {
    val daysSinceEpoch = (year - 2000).toDouble() * 365.25 + (dayOfYear - 1.0)
    val t = daysSinceEpoch / 36525.0

    // 平黄经与平近点角（Meeus 低阶太阳位置，只取黄经分量）。
    val meanLongitude = 280.46646 + 36000.76983 * t
    val meanAnomaly = 357.52911 + 35999.05029 * t

    // 中心差：地球轨道偏心率带来的真近点角修正，单位度。
    val center = 1.9146 * sin(toRadians(meanAnomaly)) +
        0.01999 * sin(toRadians(2.0 * meanAnomaly)) +
        0.000289 * sin(toRadians(3.0 * meanAnomaly))

    // 光行差常数项近似扣除；章动在本精度档忽略。
    val trueLongitude = meanLongitude + center - 0.00569
    return normalizeDegrees(trueLongitude)
}

/** 角度归一到 [0, 360)；非有限值交由上层判 invalid，这里只兜有限值。 */
internal fun normalizeDegrees(deg: Double): Double {
    if (!deg.isFinite()) return 0.0
    var v = deg % 360.0
    if (v < 0.0) v += 360.0
    if (v >= 360.0) v -= 360.0
    return v
}
