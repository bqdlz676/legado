package io.legado.app.core.a2.unitconv2

import kotlin.math.abs
import kotlin.math.isFinite

/**
 * 度量换算核心件。
 *
 * 口径：长度 / 质量走基准单位系数折换；温度走摄氏仿射通路；双向同公式；
 * 结果按半偶数进位舍入；非有限与越界结果钳到 ±[BOUND_RESULT]；
 * 单位未收录、量纲互算、输入非有限判非法。纯计算，无 IO、无线程、无可变全局。
 */
object UnitConvCore2 {

    /** 结果取值边界（基准单位量纲下的数值上限）。 */
    const val BOUND_RESULT: Double = 1e9

    /** 默认小数位档位。 */
    const val DEFAULT_DECIMALS: Int = 4

    /**
     * 换算一个度量值。
     *
     * @param value 待换算数值
     * @param from 源单位符号或别名
     * @param to 目标单位符号或别名
     * @param decimals 保留小数位；<0 推定回默认档位
     */
    fun convert(
        value: Double,
        from: String,
        to: String,
        decimals: Int = DEFAULT_DECIMALS,
    ): ConvOut2 {
        if (!value.isFinite()) {
            return ConvOut2(value, from, to, null, null, ConvMark2.INVALID, "输入数值非有限数（NaN / 无穷）")
        }

        var effDecimals = decimals
        var mark = ConvMark2.PLAIN
        var issue: String? = null
        if (decimals < 0) {
            mark = ConvMark2.ASSUMED
            effDecimals = DEFAULT_DECIMALS
            issue = "小数位为负，推定回默认 $DEFAULT_DECIMALS 位"
        }

        val fromDef = UnitConvRules2.lookup(from)
            ?: return ConvOut2(value, from, to, null, null, ConvMark2.INVALID, "源单位「$from」未收录")
        val toDef = UnitConvRules2.lookup(to)
            ?: return ConvOut2(value, from, to, null, null, ConvMark2.INVALID, "目标单位「$to」未收录")
        if (fromDef.dim != toDef.dim) {
            return ConvOut2(value, from, to, null, null, ConvMark2.INVALID, "长度 / 质量 / 温度两类量纲不可互算")
        }

        val raw = when (fromDef.dim) {
            Dim2.TEMPERATURE -> celsiusToTarget(temperatureToCelsius(value, fromDef.canonical), toDef.canonical)
            else -> value * fromDef.factorToBase / toDef.factorToBase
        }

        var result = raw
        when {
            !result.isFinite() -> {
                mark = ConvMark2.CLAMPED
                result = if (result < 0) -BOUND_RESULT else BOUND_RESULT
                issue = "换算结果非有限，钳到取值边界"
            }
            abs(result) > BOUND_RESULT -> {
                mark = ConvMark2.CLAMPED
                result = if (result < 0) -BOUND_RESULT else BOUND_RESULT
                issue = "换算结果越界，钳到 ±$BOUND_RESULT"
            }
        }
        result = UnitConvRules2.roundHalfEven(result, effDecimals)
        return ConvOut2(value, from, to, result, fromDef.dim, mark, issue)
    }

    /** 任意温度 → 摄氏。 */
    private fun temperatureToCelsius(value: Double, from: String): Double = when (from) {
        "f" -> (value - 32.0) * 5.0 / 9.0
        "k" -> value - 273.15
        else -> value
    }

    /** 摄氏 → 任意温度。 */
    private fun celsiusToTarget(celsius: Double, to: String): Double = when (to) {
        "f" -> celsius * 9.0 / 5.0 + 32.0
        "k" -> celsius + 273.15
        else -> celsius
    }
}
