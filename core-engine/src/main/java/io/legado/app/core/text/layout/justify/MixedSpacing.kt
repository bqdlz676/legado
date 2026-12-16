package io.legado.app.core.text.layout.justify

/**
 * 中西混排间隙：汉字与半角（拉丁 / 数字）之间加 1/4 字宽；数字与其单位（后随拉丁字母）间不加。
 *
 * 〔口径边界〕本件只算相邻两槽之间的附加间隙，不负责断行禁则；禁则归断行件。间隙与禁则的
 * 相互影响见交付报告「二阶三阶影响」一节。
 */
object MixedSpacing {

    /** 混排间隙策略：可整体关闭；关闭后相邻字符之间不加附加间隙。 */
    enum class Policy {

        /** 开启：汉字 ↔ 半角之间补 1/4 字宽。 */
        ENABLED,

        /** 关闭：相邻字符贴排，间隙为 0。 */
        DISABLED,
    }

    /** 间隙系数：汉字 ↔ 半角之间补 1/4 字宽（东亚排版惯例，避免汉字与西文贴死）。 */
    const val CJK_LATIN_GAP_RATIO: Float = 0.25f

    /**
     * 计算相邻两槽之间的附加间隙宽（不含字身宽）。
     *
     * 规则顺序：策略关闭 → 空白邻接 → 数字—单位免隙 → 汉字 ↔ 半角补隙；其余邻接为 0。
     */
    fun gap(left: CharSlot, right: CharSlot, charWidth: Float, policy: Policy): Float {
        if (policy == Policy.DISABLED) return 0f
        if (left.kind == CharKind.WHITESPACE || right.kind == CharKind.WHITESPACE) return 0f

        val leftCjk = left.kind == CharKind.HANZI || left.kind == CharKind.HANZI_PUNCT
        val rightCjk = right.kind == CharKind.HANZI || right.kind == CharKind.HANZI_PUNCT
        val leftHalf = left.kind == CharKind.LATIN || left.kind == CharKind.DIGIT
        val rightHalf = right.kind == CharKind.LATIN || right.kind == CharKind.DIGIT

        // 数字—单位：数字后直接跟拉丁字母（如 12kg），中间不加间隙，避免把单位撑开脱节。
        if (left.kind == CharKind.DIGIT && right.kind == CharKind.LATIN) return 0f

        if ((leftCjk && rightHalf) || (leftHalf && rightCjk)) {
            return charWidth * CJK_LATIN_GAP_RATIO
        }
        return 0f
    }
}
