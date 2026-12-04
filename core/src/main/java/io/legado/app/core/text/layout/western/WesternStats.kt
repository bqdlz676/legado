package io.legado.app.core.text.layout.western

/**
 * 西文排版统计：西文词数、被断次数、整串溢出次数、溢出串前 N 条清单。
 *
 * 〔口径〕统计只汇总量级，不回写排版结果；值对象不可变。溢出清单只留前
 * [sampleLimit] 条，避免长文档把统计对象撑成串表；溢出总次数另列在
 * [overflowCount]，不靠清单长度反推。
 */
data class WesternStats(
    val wordCount: Int,
    val hyphenBreakCount: Int,
    val overflowCount: Int,
    val overflowSamples: List<String>,
) {

    /** 是否零统计（空输入兜底用）。 */
    val isEmpty: Boolean
        get() = wordCount == 0 && hyphenBreakCount == 0 && overflowCount == 0

    companion object {

        /** 零统计口径。 */
        val Empty: WesternStats = WesternStats(0, 0, 0, emptyList())
    }

    /**
     * 统计累加器：排版循环边排边记，收尾 [build] 出不可变快照。
     *
     * @param sampleLimit 溢出清单保留条数；超出部分只计入次数，不进清单。
     */
    class Builder(
        private val sampleLimit: Int = 10,
    ) {
        private var words = 0
        private var breaks = 0
        private val overflows = mutableListOf<String>()

        /** 喂入一个词元；只有西文词计入词数。 */
        fun addToken(token: WordToken) {
            if (token.kind == TokenKind.LATIN_WORD) words++
        }

        /** 记一次词元在断点处被拆开。 */
        fun recordBreak() {
            breaks++
        }

        /** 记一次整串溢出；原文入清单，清单长度受 [sampleLimit] 约束。 */
        fun recordOverflow(text: String) {
            overflows.add(text)
        }

        /** 出不可变统计快照。 */
        fun build(): WesternStats = WesternStats(
            wordCount = words,
            hyphenBreakCount = breaks,
            overflowCount = overflows.size,
            overflowSamples = overflows.take(sampleLimit),
        )
    }
}
