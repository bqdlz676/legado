package io.legado.app.core.text.layout.bookear

/**
 * 叶次标记裁决状态。
 */
enum class LeafMarkStatus {

    /** 汉字叶次标记落栏。 */
    OK,

    /** n ≤0：无叶次可标，返空串。 */
    INVALID,

    /** n 超可注入上限：只留数字。 */
    OVER_CAP,

    /** 标记估算总宽超过栏宽：只留数字。 */
    TOO_WIDE,
}

/**
 * 叶次标记结果。
 *
 * @property text 落栏标记；[LeafMarkStatus.INVALID] 时为空串，降级态只含数字。
 * @property status 裁决状态，见 [LeafMarkStatus]。
 * @property overCap 是否超上限。
 * @property tooWide 是否过宽。
 */
data class LeafMarkResult(
    val text: String,
    val status: LeafMarkStatus,
    val overCap: Boolean,
    val tooWide: Boolean,
)

/**
 * 汉字叶次标记：一叶、二叶……十叶、十一叶……；不用阿拉伯数字入栏。
 *
 * 〔确定性〕纯函数：同一 n 两次调用逐字相同，不碰随机数与全局状态。
 * 〔降级次序〕n ≤0 返空；超上限只留数字；估算总宽超栏宽也只留数字。
 * 〔宽度口径〕竖排单列下标记估算总宽 = 字数 × 字号；真实字面宽由上层测量器回灌。
 */
object LeafMark {

    /** 可注入叶次上限：超出只留数字，不拼超长汉字串。 */
    const val DEFAULT_CAP: Int = 9999

    private val DIGITS = "零一二三四五六七八九".toCharArray()
    private val UNITS = listOf("", "十", "百", "千")

    /**
     * 生成叶次标记。
     *
     * @param n 叶次（1 基）；≤0 判 invalid 返空。
     * @param widthPx 栏宽（px），过宽判据。
     * @param charSizePx 栏内字号（px），估算单字宽。
     * @param cap 可注入上限，默认 [DEFAULT_CAP]。
     */
    fun leafMark(
        n: Int,
        widthPx: Float,
        charSizePx: Float,
        cap: Int = DEFAULT_CAP,
    ): LeafMarkResult {
        if (n <= 0) {
            return LeafMarkResult("", LeafMarkStatus.INVALID, overCap = false, tooWide = false)
        }
        if (n > cap) {
            return LeafMarkResult(n.toString(), LeafMarkStatus.OVER_CAP, overCap = true, tooWide = false)
        }

        val han = hanNumeral(n) + "叶"
        val extent = han.length * charSizePx
        if (charSizePx <= 0f || extent > widthPx) {
            return LeafMarkResult(n.toString(), LeafMarkStatus.TOO_WIDE, overCap = false, tooWide = true)
        }
        return LeafMarkResult(han, LeafMarkStatus.OK, overCap = false, tooWide = false)
    }

    /** 1..9999 汉字数词：十作「十」不作「一十」；11..19 起省首「一」。 */
    private fun hanNumeral(n: Int): String {
        if (n == 10) return "十"
        val raw = buildUnits(n)
        return if (n in 11..19) raw.removePrefix("一十") else raw
    }

    private fun buildUnits(n: Int): String {
        val digits = n.toString().map { it.digitToInt() }
        val sb = StringBuilder()
        var pendingZero = false
        digits.forEachIndexed { i, d ->
            val unit = UNITS[digits.size - 1 - i]
            if (d == 0) {
                pendingZero = true
            } else {
                if (pendingZero) {
                    sb.append("零")
                    pendingZero = false
                }
                sb.append(DIGITS[d]).append(unit)
            }
        }
        return sb.toString()
    }
}
