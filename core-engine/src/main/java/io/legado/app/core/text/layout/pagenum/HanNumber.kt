package io.legado.app.core.text.layout.pagenum

/**
 * 整数转汉字数字的回执：转换文本与非法 / 超位留痕。
 *
 * 〔口径〕1..9999 按千 / 百 / 十 / 个四位展开，缺位补「零」连读；n ≤0 判 [invalid]
 * 返空串；n > [HAN_CAP] 判 [invalid] 返空串并标 [overRange]——四位汉字位阶不够用，
 * 不硬凑「万」位以免与古籍卷次「万」混用。本件为纯函数：同一 n 两次调用逐字相同。
 *
 * @property text 汉字页码；非法为空串。
 * @property invalid 入参非法（≤0 或超位阶上限）。
 * @property overRange n > 9999，汉字位阶无法表示。
 */
data class HanNumber(
    val text: String,
    val invalid: Boolean,
    val overRange: Boolean,
) {

    companion object {

        /** 汉字页码位阶上限：千位满四位。 */
        const val HAN_CAP: Int = 9999

        private const val DIGITS = "零一二三四五六七八九"

        /**
         * 整数转汉字数字。
         *
         * @param n 页码（1 基）；≤0 判 [HanNumber.invalid]；>9999 标 [HanNumber.overRange]。
         */
        fun han(n: Int): HanNumber {
            if (n <= 0) {
                return HanNumber(text = "", invalid = true, overRange = false)
            }
            if (n > HAN_CAP) {
                return HanNumber(text = "", invalid = true, overRange = true)
            }
            val text = convert(n)
            // 不变量：不得出现「一百零十」这类错形——十位前补零后必须带「一」。
            check(!text.contains("零十")) { "汉字数字出现「零十」错形：$n → $text" }
            return HanNumber(text = text, invalid = false, overRange = false)
        }

        /** 1..9999 数位展开：缺位补「零」；十几且十位为最高位时省首「一」（10→十）。 */
        private fun convert(n: Int): String {
            if (n < 10) return DIGITS[n].toString()

            val units = arrayOf("千", "百", "十", "")
            val digits = intArrayOf(n / 1000, (n / 100) % 10, (n / 10) % 10, n % 10)
            val sb = StringBuilder()
            var pendingZero = false

            for (i in 0..3) {
                val d = digits[i]
                if (d == 0) {
                    // 高位已落字后的零位挂起，待下一个非零位前补「零」；尾零不补。
                    if (sb.isNotEmpty()) pendingZero = true
                    continue
                }
                if (pendingZero) {
                    sb.append("零")
                    pendingZero = false
                }
                val unit = units[i]
                if (unit == "十" && d == 1 && sb.isEmpty()) {
                    sb.append("十")
                } else {
                    sb.append(DIGITS[d]).append(unit)
                }
            }
            return sb.toString()
        }
    }
}
