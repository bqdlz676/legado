package io.legado.app.core.text.layout.pagenum

/**
 * 整数转罗马数字的回执：罗马文本与非法留痕。
 *
 * 〔口径〕走标准减法形（4→IV、9→IX、40→XL、90→XC、400→CD、900→CM）；
 * n ≤0 或 n > [ROMAN_CAP] 判 [invalid] 返空串。生成结果必须能被 [parse] 解析回原数，
 * 往返不一致即说明减法形表错位，直接断言拦下，不放行到排版层。
 *
 * @property text 罗马页码；非法为空串。
 * @property invalid 入参超出罗马数字可表示范围。
 */
data class Roman(
    val text: String,
    val invalid: Boolean,
) {

    companion object {

        /** 罗马数字可表示上限：经典形最大 CMXCIX（3999）。 */
        const val ROMAN_CAP: Int = 3999

        /** 减法形对照表：从大到小贪心拼，先匹配 900/400/90/40/9/4 子类。 */
        private val TABLE: List<Pair<Int, String>> = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
            100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
            10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
        )

        private val VALUES: Map<Char, Int> = mapOf(
            'I' to 1, 'V' to 5, 'X' to 10, 'L' to 50,
            'C' to 100, 'D' to 500, 'M' to 1000,
        )

        /**
         * 整数转罗马数字。
         *
         * @param n 页码（1 基）；≤0 或 >3999 判 [Roman.invalid] 返空串。
         * @param upper true 大写（I V X），false 小写（i v x）。
         */
        fun roman(n: Int, upper: Boolean = true): Roman {
            if (n <= 0 || n > ROMAN_CAP) {
                return Roman(text = "", invalid = true)
            }
            var rest = n
            val sb = StringBuilder()
            for ((value, sym) in TABLE) {
                while (rest >= value) {
                    sb.append(sym)
                    rest -= value
                }
            }
            val raw = sb.toString()
            // 往返断言：生成串必须解析回原数；解析失败说明减法形表拼错。
            check(parse(raw) == n) { "罗马数字往返解析失败：$n → $raw" }
            val text = if (upper) raw else raw.lowercase()
            return Roman(text = text, invalid = false)
        }

        /**
         * 解析罗马数字为整数；含非法字符或空串返 null。大小写不敏感。
         * 规则：当前位值小于下一位则相减，否则相加（IV=4、IX=9、XL=40、CM=900）。
         */
        fun parse(text: String): Int? {
            if (text.isEmpty()) return null
            val upper = text.uppercase()
            var total = 0
            for (i in upper.indices) {
                val cur = VALUES[upper[i]] ?: return null
                val next = if (i + 1 < upper.length) VALUES[upper[i + 1]] ?: return null else 0
                total += if (cur < next) -cur else cur
            }
            return total
        }
    }
}
