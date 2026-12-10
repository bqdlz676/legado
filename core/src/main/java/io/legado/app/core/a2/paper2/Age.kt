package io.legado.app.core.a2.paper2

import kotlin.math.exp

/**
 * 纸张老化结果。
 *
 * @param aging 泛黄老化度 0..1；unknown 时取默认老化度，invalid 归 0
 * @param unknown 年份缺失：走默认老化度支路
 * @param invalid 年份为负：不参与老化累积
 * @param years 入参年份；缺失为 null
 */
data class AgeResult(
    val aging: Double,
    val unknown: Boolean,
    val invalid: Boolean,
    val years: Double?,
)

/**
 * 纸张老化：泛黄按年份指数累积，0..1 饱和。
 *
 * 为什么用指数饱和而不是线性叠加：线性叠加在百年量级会把老化度顶出
 * 1，靠硬切丢失层次；`1 - e^(-k·年)` 天然渐近 1，年头越久泛黄越慢，
 * 符合旧纸颜色不再深变的观感。
 */
object Age {

    /** 年份缺失时的默认老化度：有底色但不按残损旧纸处理。 */
    const val DEFAULT_AGING = 0.15

    /** 老化累积速率：控制泛黄趋近饱和的快慢。 */
    private const val AGING_RATE = 0.02

    /**
     * 按年份求老化度。
     *
     * @param years 经历年份；null 标 unknown 取默认值；负值判 invalid 归 0
     */
    fun age(years: Double?): AgeResult {
        if (years == null) {
            return AgeResult(DEFAULT_AGING, unknown = true, invalid = false, years = null)
        }
        if (years < 0.0) {
            return AgeResult(0.0, unknown = false, invalid = true, years = years)
        }
        val aging = 1.0 - exp(-AGING_RATE * years)
        return AgeResult(aging.coerceIn(0.0, 1.0), unknown = false, invalid = false, years = years)
    }
}
