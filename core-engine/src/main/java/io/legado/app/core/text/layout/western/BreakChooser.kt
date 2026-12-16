package io.legado.app.core.text.layout.western

/**
 * 断点取舍：给定版心剩余宽，从候选断点里挑能让本行最满、且不破两侧 2 字母规则的一个。
 *
 * 三态出口：
 * - [Kind.SPLIT]：存在放得下的合法断点，在 [Choice.at] 处断开；
 * - [Kind.PUSH_DOWN]：候选断点都放不下，整词下推到下一行，本行不拆；
 * - [Kind.OVERFLOW]：整串本身宽过整行版心，整串保留并打标，交上层提示溢出。
 *
 * 〔口径〕字宽由调用方按 `prefixWidth` 估算传入，本件不量字、不读字体；
 * 候选断点的两侧字母规则在 [Hyphenator] 已卡过，这里再复核一遍，防止上层自造候选绕过。
 */
object BreakChooser {

    /** 取舍结果三态。 */
    enum class Kind { SPLIT, PUSH_DOWN, OVERFLOW }

    /**
     * @param at SPLIT 时的半开上界；其余态为 -1。
     * @param remainder SPLIT 时为下推残段；OVERFLOW 时为整串原文；PUSH_DOWN 为空。
     */
    data class Choice(
        val kind: Kind,
        val at: Int = -1,
        val remainder: String = "",
    ) {
        val isSplit: Boolean get() = kind == Kind.SPLIT
        val isPushDown: Boolean get() = kind == Kind.PUSH_DOWN
        val isOverflow: Boolean get() = kind == Kind.OVERFLOW
    }

    /**
     * @param token 待排词元原文。
     * @param candidates [Hyphenator.candidates] 给出的候选断点。
     * @param remainingWidth 当前行版心剩余宽。
     * @param lineWidth 整行版心宽；整串宽过它即判溢出。
     * @param prefixWidth 前缀串估宽函数；字宽口径由上层定。
     */
    fun choose(
        token: String,
        candidates: List<Int>,
        remainingWidth: Float,
        lineWidth: Float,
        prefixWidth: (String) -> Float,
    ): Choice {
        val fullWidth = prefixWidth(token)
        if (fullWidth > lineWidth) {
            return Choice(Kind.OVERFLOW, remainder = token)
        }

        val eligible = candidates.filter { at ->
            at >= Hyphenator.MIN_SIDE &&
                token.length - at >= Hyphenator.MIN_SIDE &&
                prefixWidth(token.substring(0, at)) <= remainingWidth
        }
        if (eligible.isEmpty()) {
            return Choice(Kind.PUSH_DOWN)
        }

        // 最满：取前缀宽最大者；同宽时保留候选列表原序（显式连字符断点在前）。
        val best = eligible.maxByOrNull { prefixWidth(token.substring(0, it)) }!!
        return Choice(Kind.SPLIT, at = best, remainder = token.substring(best))
    }
}
