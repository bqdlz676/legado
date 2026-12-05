package io.legado.app.core.a2.unitconv2

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 度量换算辅助件：单位登记表、别名查找、半偶数进位舍入。
 *
 * 为什么表与舍入单独成件：核心件只编排回执；新增单位、调整别名只动本件，
 * 不动回执与统计口径。基准单位：长度米、质量克、温度摄氏。
 */
object UnitConvRules2 {

    private val REGISTRY: List<UnitDef2> = listOf(
        UnitDef2("m", Dim2.LENGTH, 1.0),
        UnitDef2("km", Dim2.LENGTH, 1000.0),
        UnitDef2("cm", Dim2.LENGTH, 0.01),
        UnitDef2("mm", Dim2.LENGTH, 0.001),
        UnitDef2("yd", Dim2.LENGTH, 0.9144),
        UnitDef2("ft", Dim2.LENGTH, 0.3048),
        UnitDef2("in", Dim2.LENGTH, 0.0254),
        UnitDef2("mi", Dim2.LENGTH, 1609.344),
        UnitDef2("g", Dim2.MASS, 1.0),
        UnitDef2("kg", Dim2.MASS, 1000.0),
        UnitDef2("mg", Dim2.MASS, 0.001),
        UnitDef2("oz", Dim2.MASS, 28.349523125),
        UnitDef2("lb", Dim2.MASS, 453.59237),
        UnitDef2("c", Dim2.TEMPERATURE, 0.0),
        UnitDef2("f", Dim2.TEMPERATURE, 0.0),
        UnitDef2("k", Dim2.TEMPERATURE, 0.0),
    )

    /** 别名 → 规范符号；查找前先去空白、转小写。 */
    private val ALIASES: Map<String, String> = mapOf(
        "m" to "m", "meter" to "m", "metre" to "m",
        "km" to "km", "cm" to "cm", "mm" to "mm",
        "yd" to "yd", "ft" to "ft", "in" to "in", "mi" to "mi",
        "g" to "g", "kg" to "kg", "mg" to "mg", "oz" to "oz", "lb" to "lb",
        "c" to "c", "celsius" to "c", "°c" to "c",
        "f" to "f", "fahrenheit" to "f", "°f" to "f",
        "k" to "k", "kelvin" to "k",
    )

    /** 按符号查找登记项；未收录返 null。 */
    fun lookup(symbol: String): UnitDef2? {
        val key = symbol.trim().lowercase()
        val canonical = ALIASES[key] ?: return null
        return REGISTRY.firstOrNull { it.canonical == canonical }
    }

    /** 半偶数进位（银行家舍入）：中位向最近偶数靠，避免浮点尾差串入回执。 */
    fun roundHalfEven(value: Double, decimals: Int): Double =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_EVEN).toDouble()
}
