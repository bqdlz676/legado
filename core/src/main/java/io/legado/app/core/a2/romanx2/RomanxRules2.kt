package io.legado.app.core.a2.romanx2

/**
 * 罗马数字辅助件：字符位值表、贪心拼表、规范形正则与位值累加。
 *
 * 为什么规则表单独成件：核心件只做回执编排，减法形合法性判定与位值换算
 * 收敛在本件；后续若要扩展小写变体或新符号，只动字典与正则，不动回执口径。
 *
 * 纯内存算术：无 IO、无线程、无可变全局；入参出参均不可变。
 */
object RomanxRules2 {

    /** 经典罗马数字可表示范围：1 .. 3999（最大 MMMCMXCIX）。 */
    const val MIN: Int = 1
    const val MAX: Int = 3999

    /** 字符 → 位值表；大小写在核心件先提大写再查。 */
    val CHAR_VALUES: Map<Char, Int> = mapOf(
        'I' to 1, 'V' to 5, 'X' to 10, 'L' to 50,
        'C' to 100, 'D' to 500, 'M' to 1000,
    )

    /** 贪心拼表：从大到小，先挂 900/400/90/40/9/4 减法子类。 */
    val GREEDY_TABLE: List<Pair<Int, String>> = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
    )

    /**
     * 规范形正则：千位 M{0,3}，百 / 十 / 个位各走「减法对 | 五值前缀 + 累加」两支。
     * 命中即排除 IIII、VX、IC、DD、LL、VV 等非经典写法。
     */
    val CANONICAL: Regex = Regex(
        "^M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})$"
    )

    /** 查字符位值；非罗马字符返 null。 */
    fun charValue(ch: Char): Int? = CHAR_VALUES[ch.uppercaseChar()]

    /**
     * 按减法规则累加位值：当前位小于下一位则相减，否则相加。
     * 调用方须先过 [CANONICAL]；本函数只做算术，不判规范形。
     */
    fun accumulate(upper: String): Int {
        var total = 0
        for (i in upper.indices) {
            val cur = CHAR_VALUES[upper[i]] ?: return 0
            val next = if (i + 1 < upper.length) CHAR_VALUES[upper[i + 1]] ?: 0 else 0
            total += if (cur < next) -cur else cur
        }
        return total
    }

    /** 贪心拼罗马串；入参须已在 1..3999。 */
    fun greedyBuild(n: Int): String {
        var rest = n
        val sb = StringBuilder()
        for ((value, sym) in GREEDY_TABLE) {
            while (rest >= value) {
                sb.append(sym)
                rest -= value
            }
        }
        return sb.toString()
    }
}
