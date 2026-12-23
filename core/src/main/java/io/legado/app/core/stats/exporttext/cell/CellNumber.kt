package io.legado.app.core.stats.exporttext.cell

import kotlin.math.roundToLong

/**
 * 数字格式化：整数不带小数，小数保留固定位，负零归一为 0。
 *
 * 为什么单独归一负零：浮点 -0.0 直接格式化会打出 "-0" / "-0.00"，
 * 报表上出现负零属于展示瑕疵；本件在入口把 -0.0 折成正零，符号丢弃。
 * 四舍五入走 [kotlin.math.roundToLong]，不依赖 Locale、不读系统钟。
 */
object CellNumber {

    /** 整数串：不带小数点；null 按 0 计。 */
    fun integer(value: Long?): String = (value ?: 0L).toString()

    /** 负零 / 正零归一：值等于 0 即按 0 处理。 */
    private fun normalize(value: Double): Double = if (value == 0.0) 0.0 else value

    /**
     * 定点小数：保留 [digits] 位，四舍五入；负零归一。
     * @param digits 小数位；越界按 0 与 9 钳住。
     */
    fun fixed(value: Double, digits: Int): String {
        val d = digits.coerceIn(0, 9)
        val n = normalize(value)
        val scale = 10.0.pow(d)
        var scaled = (n * scale).roundToLong()
        val sign = if (scaled < 0) {
            scaled = -scaled
            "-"
        } else {
            ""
        }
        val longPart = scaled / scale.toLong()
        if (d == 0) return "$sign$longPart"
        val frac = (scaled % scale.toLong()).toString().padStart(d, '0')
        return "$sign$longPart.$frac"
    }

    /** 10 的 [d] 次幂；d 钳在 0..9。 */
    private fun Double.pow(d: Int): Double {
        var p = 1.0
        repeat(d) { p *= 10.0 }
        return p
    }
}
