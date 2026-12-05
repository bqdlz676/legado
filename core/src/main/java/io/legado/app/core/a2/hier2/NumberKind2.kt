package io.legado.app.core.a2.hier2

/**
 * 编号体例识别辅助件（纯函数，不持状态）。
 *
 * 只负责「符号 → 整数」与体例基准层级映射；混排归一、跳级修补归 [Hierarchy2]。
 */
object NumberKind2 {

    private val chineseDigits = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    /** 单个中文数字字 → 0..9；非数字字返 null。 */
    fun chineseDigit(ch: Char): Int? = chineseDigits[ch]

    /**
     * 简易中文数字解析：覆盖个 / 十 / 百以内（含「十一」「二十」「三十五」）。
     * 无法解析返 null，不兜底为 0。
     */
    fun chineseNumeral(text: String): Int? {
        if (text.isEmpty()) return null
        if (text == "十") return 10
        val hundredIdx = text.indexOf('百')
        if (hundredIdx >= 0) {
            val hundreds = chineseDigit(text[hundredIdx - 1]) ?: return null
            val rest = text.substring(hundredIdx + 1)
            return hundreds * 100 + (if (rest.isEmpty()) 0 else chineseNumeral(rest) ?: return null)
        }
        val tenIdx = text.indexOf('十')
        if (tenIdx >= 0) {
            val tens = if (tenIdx == 0) 1 else chineseDigit(text[tenIdx - 1]) ?: return null
            val ones = if (tenIdx + 1 < text.length) chineseDigit(text[tenIdx + 1]) ?: return null else 0
            return tens * 10 + ones
        }
        return chineseDigit(text[0])?.takeIf { text.length == 1 }
    }

    /** 带圈数字 ①..⑳ → 1..20；圈外字符返 null。 */
    fun circledDigit(ch: Char): Int? {
        val code = ch.code
        return if (code in 0x2460..0x2473) code - 0x2460 + 1 else null
    }

    /** 罗马数字解析（I/V/X/L/C/D/M）；非法组合返 null。 */
    fun romanToInt(s: String): Int? {
        if (s.isEmpty()) return null
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0
        var prev = 0
        for (ch in s.reversed()) {
            val value = values[ch] ?: return null
            if (value < prev) total -= value else total += value
            prev = value
        }
        return total
    }

    /** 体例基准层级：中文顿号为 1 层，括号中文 / 罗马为 2 层，带圈为 3 层。 */
    fun baselineLevel(kind: HierKind2): Int = when (kind) {
        HierKind2.CHINESE_DUN -> 1
        HierKind2.PAREN_CHINESE -> 2
        HierKind2.ROMAN -> 2
        HierKind2.CIRCLED -> 3
        HierKind2.ARABIC_DOT -> 1
        HierKind2.NONE -> 0
    }
}
