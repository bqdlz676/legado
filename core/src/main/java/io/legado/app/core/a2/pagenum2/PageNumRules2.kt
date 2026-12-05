package io.legado.app.core.a2.pagenum2

/**
 * 数值解析辅助件（纯查表 / 纯函数，无 IO、无线程、无可变全局、无正则）。
 *
 * 三条解析支路：半角 / 全角阿拉伯数字、罗马数字、中文数字；核心件按
 * 阿拉伯 → 罗马 → 中文的顺序回退尝试，谁先成功用谁。
 */
object PageNumRules2 {

    /** 页码位阶上界：四位以内。 */
    const val MAX: Int = 9999

    private val ROMAN_VALUE: Map<Char, Int> = mapOf(
        'I' to 1, 'V' to 5, 'X' to 10, 'L' to 50,
        'C' to 100, 'D' to 500, 'M' to 1000,
    )

    private val HAN_DIGIT: Map<Char, Int> = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '三' to 3,
        '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    /** 是否中文数字字符（数位 + 十百千位阶）。 */
    fun isHanChar(ch: Char): Boolean =
        HAN_DIGIT.containsKey(ch) || ch == '十' || ch == '百' || ch == '千'

    /** 是否半角阿拉伯数字。 */
    fun isArabicDigit(ch: Char): Boolean = ch in '0'..'9'

    /** 是否全角阿拉伯数字（０-９）。 */
    fun isFullwidthDigit(ch: Char): Boolean = ch in '０'..'９'

    /** 是否罗马数字字符（大小写不敏感）。 */
    fun isRomanChar(ch: Char): Boolean =
        ROMAN_VALUE.containsKey(ch.uppercaseChar())

    /** 串内是否含罗马小写字母（推定用）。 */
    fun hasLowerRoman(s: String): Boolean = s.any { it.isLowerCase() && isRomanChar(it) }

    /** 串内是否含全角数字（推定用）。 */
    fun hasFullwidthDigit(s: String): Boolean = s.any { isFullwidthDigit(it) }

    /**
     * 解析阿拉伯数字（半角 / 全角混排均可）；空串或含非数字返 null。
     */
    fun parseArabic(s: String): Int? {
        if (s.isEmpty()) return null
        var value = 0
        for (ch in s) {
            val d = when {
                isArabicDigit(ch) -> ch - '0'
                isFullwidthDigit(ch) -> ch - '０'
                else -> return null
            }
            value = value * 10 + d
        }
        return value
    }

    /**
     * 解析罗马数字：字符子集校验 + 位值累加（小值在大值前作减法）；
     * 值须在 1..3999，否则返 null。
     */
    fun parseRoman(s: String): Int? {
        if (s.isEmpty()) return null
        val upper = s.uppercase()
        for (ch in upper) {
            if (!ROMAN_VALUE.containsKey(ch)) return null
        }
        var total = 0
        var i = 0
        while (i < upper.length) {
            val cur = ROMAN_VALUE[upper[i]]!!
            val next = if (i + 1 < upper.length) ROMAN_VALUE[upper[i + 1]]!! else 0
            if (cur < next) total -= cur else total += cur
            i++
        }
        if (total < 1 || total > 3999) return null
        return total
    }

    /**
     * 解析中文数字：支持 零〇一二三四五六七八九 + 十百千；值须在 1..9999。
     * 例：十二→12，二十→20，一百零八→108。
     */
    fun parseHan(s: String): Int? {
        if (s.isEmpty()) return null
        var total = 0
        var section = 0
        var number = 0
        var sawUnit = false
        for (ch in s) {
            when {
                HAN_DIGIT[ch] != null -> number = HAN_DIGIT[ch]!!
                ch == '十' -> { section += (if (number == 0) 1 else number) * 10; number = 0; sawUnit = true }
                ch == '百' -> { section += number * 100; number = 0; sawUnit = true }
                ch == '千' -> { section += number * 1000; number = 0; sawUnit = true }
                else -> return null
            }
        }
        total = section + number
        if (!sawUnit && HAN_DIGIT[s[0]] == null) return null
        if (total < 1 || total > MAX) return null
        return total
    }

    /** 顺序回退：阿拉伯 → 罗马 → 中文；全部失败返 null。 */
    fun parseNumber(s: String): Int? =
        parseArabic(s) ?: parseRoman(s) ?: parseHan(s)
}
