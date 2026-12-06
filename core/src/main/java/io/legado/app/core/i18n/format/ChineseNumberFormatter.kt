package io.legado.app.core.i18n.format

/**
 * 中文数字读数件：阿拉伯整数 0..9999 转中文（三 → 三，12 → 十二，105 → 一百零五）。
 *
 * 为什么归 core/i18n/format：量词拼接先把数字读成中文，本件只负责读数口径；
 * 纯 JVM 纯函数，不依赖资源文件、不碰系统钟与随机数。
 *
 * 边界：负数 / 超 9999 不在简化读数口径内，保留阿拉伯数字并标相应标记，不硬译；
 * 口语收口：十位独立为 1 时「一十」读作「十」（10、11、19）；空位用「零」补读。
 */
object ChineseNumberFormatter {

    /** 读数标记：PLAIN 口径内直译；NEGATIVE 负数保留阿拉伯；RANGE_CLAMP 超 9999 保留阿拉伯。 */
    enum class Mark { PLAIN, NEGATIVE, RANGE_CLAMP }

    /** 读数回执：[text] 出口文案；[mark] 口径；[reason] 边界留痕。 */
    data class ChineseNumberResult(
        val text: String,
        val mark: Mark,
        val reason: String,
    )

    /** 中文数字位序：零一二三四五六七八九，下标即数值。 */
    private val DIGITS: String = "零一二三四五六七八九"

    /** 四位位级单位：千、百、十、个（个位不缀单位）。 */
    private val UNITS: Array<String> = arrayOf("千", "百", "十", "")

    /** 简化读数上限：万及以上进单位体系，留待短单位件处理，本件不译。 */
    private const val MAX_SIMPLE: Long = 9999

    /** 取第 pos 位数字：pos 0=千位 … 3=个位；纯整除 / 取模，不调数学库。 */
    private fun digitAt(n: Int, pos: Int): Int {
        var v = n
        repeat(3 - pos) { v /= 10 }
        return v % 10
    }

    /**
     * 读数入口：[number] 非负整数口径内译中文；越界 / 负数保留原阿拉伯数字串，
     * 标记显式带回，不抛异常、不返回空串。
     */
    fun format(number: Long): ChineseNumberResult {
        if (number < 0) {
            return ChineseNumberResult(
                text = number.toString(),
                mark = Mark.NEGATIVE,
                reason = "负数不在中文量词读数口径内，保留阿拉伯数字",
            )
        }
        if (number > MAX_SIMPLE) {
            return ChineseNumberResult(
                text = number.toString(),
                mark = Mark.RANGE_CLAMP,
                reason = "超过 0..9999 简化读数口径，保留阿拉伯数字",
            )
        }
        val n = number.toInt()
        if (n == 0) return ChineseNumberResult("零", Mark.PLAIN, "零")

        val digits = IntArray(4) { pos -> digitAt(n, pos) }
        val sb = StringBuilder()
        var pendingZero = false
        for (i in 0 until 4) {
            val d = digits[i]
            if (d == 0) {
                pendingZero = true
                continue
            }
            if (pendingZero && sb.isNotEmpty()) sb.append('零')
            pendingZero = false
            sb.append(DIGITS[d])
            sb.append(UNITS[i])
        }

        // 口语收口：千、百位皆空且十位为 1 时，「一十」读作「十」（10、11、15、19）。
        var text = sb.toString()
        if (digits[0] == 0 && digits[1] == 0 && digits[2] == 1 && text.startsWith("一十")) {
            text = text.removePrefix("一")
        }
        return ChineseNumberResult(text, Mark.PLAIN, "0..9999 中文读数")
    }
}
