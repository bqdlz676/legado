package io.legado.app.core.text.layout.western

/**
 * 中西混排间隙：判定相邻两槽之间要不要补一道窄隙（1/4 字宽）。
 *
 * 〔口径〕本件只算附加间隙宽，不含字身；断行禁则归断行件。规则顺序：
 * 策略关闭 → 空白邻接 → 数字—单位免隙 → 中文—标点免隙 → 中文 ↔ 半角补隙。
 */
object CjkLatinSpacing {

    /** 间隙策略：可整体关闭；关闭后相邻字符贴排，间隙恒为 0。 */
    enum class Policy {

        /** 开启：汉字 ↔ 半角之间补 1/4 字宽。 */
        ENABLED,

        /** 关闭：不补任何附加间隙。 */
        DISABLED,
    }

    /** 窄隙系数：汉字 ↔ 半角之间补 1/4 字宽（东亚混排惯例，避免贴死）。 */
    const val GAP_RATIO: Float = 0.25f

    /**
     * 计算相邻两槽之间的附加间隙宽。
     *
     * @param left  左槽字符。
     * @param right 右槽字符。
     * @param charWidth 单字身宽，窄隙按其比例折算。
     * @param policy 间隙策略；[Policy.DISABLED] 时直接返回 0。
     */
    fun gap(left: Char, right: Char, charWidth: Float, policy: Policy): Float {
        if (policy == Policy.DISABLED) return 0f
        if (left.isWhitespace() || right.isWhitespace()) return 0f

        // 数字—单位：数字后直接跟拉丁字母（如 12kg、3cm）不加隙，避免单位被撑开脱节。
        if (left.isDigit() && right.isLatin()) return 0f

        // 中文与标点之间不加隙：标点随前字，不另留呼吸位。
        if (isCjk(left) && isCjkPunct(right)) return 0f
        if (isCjkPunct(left) && isCjk(right)) return 0f

        val leftCjk = isCjk(left)
        val rightCjk = isCjk(right)
        val leftHalf = left.isLatin() || left.isDigit()
        val rightHalf = right.isLatin() || right.isDigit()
        if ((leftCjk && rightHalf) || (leftHalf && rightCjk)) {
            return charWidth * GAP_RATIO
        }
        return 0f
    }

    private fun Char.isLatin(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun isCjk(c: Char): Boolean =
        c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF

    private fun isCjkPunct(c: Char): Boolean = when (c.code) {
        in 0x3000..0x303F,  // 、。〈〉《》「」『』〆
        in 0xFF00..0xFFEF,  // 全角括号 / 全角标点
        0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2026, 0x00B7 -> true
        else -> false
    }
}
