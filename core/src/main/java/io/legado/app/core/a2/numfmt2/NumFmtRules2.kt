package io.legado.app.core.a2.numfmt2

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 数字格式辅助件：舍入档映射、整数位分组、小数位拆字。
 *
 * 为什么分组与拆字单独成件：核心件只编排回执；字串切分规则收敛在本件，
 * 后续要加全角分隔符 / 四位分组（万级）只动本件，不动回执与统计口径。
 */
object NumFmtRules2 {

    /** 默认分组宽度（三位千分位）。 */
    const val DEFAULT_GROUP_WIDTH: Int = 3

    /** 舍入档 → 平台 RoundingMode 的显式映射；不依赖 Locale 默认行为。 */
    fun toRoundingMode(mode: RoundMode2): RoundingMode = when (mode) {
        RoundMode2.HALF_UP -> RoundingMode.HALF_UP
        RoundMode2.HALF_EVEN -> RoundingMode.HALF_EVEN
        RoundMode2.DOWN -> RoundingMode.DOWN
        RoundMode2.UP -> RoundingMode.UP
    }

    /**
     * 整数位从右往左按固定宽度切块，块间插分隔符。
     * @param intDigits 非负整数字符串（无前导符号、无小数点）
     * @param width 分组宽度（≥1）
     * @param sep 分组分隔符
     */
    fun groupDigits(intDigits: String, width: Int, sep: Char): String {
        if (intDigits.isEmpty()) return "0"
        val chunks = mutableListOf<String>()
        var rest = intDigits
        while (rest.length > width) {
            chunks.add(rest.substring(rest.length - width))
            rest = rest.substring(0, rest.length - width)
        }
        chunks.add(rest)
        return chunks.asReversed().joinToString(sep.toString())
    }

    /**
     * 把定标 BigDecimal 拆成整数位串与小数字符串；小数位补尾随零到 decimals。
     * @return Pair(整数位串, 小数字符串)；decimals=0 时小数字符串为空。
     */
    fun splitIntegerFraction(value: BigDecimal, decimals: Int): Pair<String, String> {
        if (decimals <= 0) {
            return value.toBigInteger().toString() to ""
        }
        val scaled = value.movePointRight(decimals).setScale(0, RoundingMode.DOWN)
        val all = scaled.toBigInteger().toString().padStart(decimals + 1, '0')
        val intPart = all.substring(0, all.length - decimals)
        val fracPart = all.substring(all.length - decimals)
        return intPart to fracPart
    }
}
