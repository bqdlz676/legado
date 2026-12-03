package io.legado.app.core.text.layout.running

/**
 * 汉字页码结果：转换后文本与非法 / 超上限留痕。
 *
 * 〔口径〕1..9999 走汉字数位（一、二…十、十一…二十、二十一…九十九、一百…）；
 * n ≤0 判 [invalid] 返空串；n 超可注入上限标 [overCap]，只保留阿拉伯数字。
 * 本件为纯函数：同一 n 两次调用逐字相同，无 IO、无 clock、无随机。
 */
data class HanPage(
    /** 页码文本：合法为汉字页码，超上限为阿拉伯数字，非法为空串。 */
    val text: String,
    /** n ≤0：非法入参。 */
    val invalid: Boolean,
    /** n 超上限：汉字位阶不够用，回落数字。 */
    val overCap: Boolean,
) {

    companion object {
        /** 汉字页码可注入上限：超过即回落阿拉伯数字。 */
        const val DEFAULT_CAP: Int = 9999

        private val DIGITS = "零一二三四五六七八九"

        /**
         * 阿拉伯页码转汉字页码。
         *
         * @param n 页码（1 基）；≤0 判 [HanPage.invalid] 返空串。
         * @param cap 可注入上限，缺省 [DEFAULT_CAP]；超出标 [HanPage.overCap]。
         */
        fun hanPage(n: Int, cap: Int = DEFAULT_CAP): HanPage {
            if (n <= 0) {
                return HanPage(text = "", invalid = true, overCap = false)
            }
            if (n > cap) {
                return HanPage(text = n.toString(), invalid = false, overCap = true)
            }
            return HanPage(text = convert(n), invalid = false, overCap = false)
        }

        /** 1..9999 数位展开：千 / 百 / 十 / 个，缺位补「零」连读；十几省首「一」。 */
        private fun convert(n: Int): String {
            if (n < 10) return DIGITS[n].toString()

            val units = arrayOf("", "十", "百", "千")
            val digits = intArrayOf(n / 1000, (n / 100) % 10, (n / 10) % 10, n % 10)
            val sb = StringBuilder()
            var pendingZero = false

            for (i in 0..3) {
                val d = digits[i]
                val unit = units[3 - i]
                if (d == 0) {
                    if (sb.isNotEmpty()) pendingZero = true
                    continue
                }
                if (pendingZero) {
                    sb.append("零")
                    pendingZero = false
                }
                // 十位为 1 且十几（十位即最高位）：省「一」，作「十」。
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
