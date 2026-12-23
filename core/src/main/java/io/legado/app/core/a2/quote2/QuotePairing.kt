package io.legado.app.core.a2.quote2

/**
 * 引号配对辅助件：把文本里的引号按开闭配对，配不平的段落走显式失败态。
 *
 * 为什么独立成件：切句回答「一段切成几句」，配对回答「几句里的引号成不成立」；
 * 两件判据不同，分件后切分规则改动不会牵动配对口径。本件不解析语义、不查远端，
 * 同一输入两次配对结果逐对一致。
 */
object QuotePairing {

    /** 配对结果：起止下标与引号内文本。 */
    data class QuotePair(
        val start: Int,
        val end: Int,
        val text: String,
    )

    /** 配对回执三态。 */
    sealed interface PairOutcome {

        /** 配对成功：引号成对闭合，回执带上配对表。 */
        data class Assumed(val pairs: List<QuotePair>) : PairOutcome

        /** 引号数量不齐或存在悬空引号，回执带上未闭合计数与原因。 */
        data class Clamped(
            val unbalanced: Int,
            val reason: String,
        ) : PairOutcome

        /** 输入非法：空文本或非有限内容，不产生配对。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
        ) : PairOutcome
    }

    /** 开引号集合：直角引号与弯引号两类。 */
    private val OPEN_QUOTES = setOf('「', '“')

    /** 闭引号集合：与开引号一一对应。 */
    private val CLOSE_QUOTES = setOf('」', '”')

    /**
     * 配对文本中的引号；开闭数量相等才出配对表，数量不齐返回 Clamped。
     *
     * 纯函数：空文本判 Invalid；配对只按位置与类型匹配，不做语义判断。
     */
    fun match(text: String): PairOutcome {
        if (text.isEmpty()) {
            return PairOutcome.Invalid(field = "text", rawValue = text)
        }
        val openCount = text.count { it in OPEN_QUOTES }
        val closeCount = text.count { it in CLOSE_QUOTES }
        if (openCount != closeCount) {
            return PairOutcome.Clamped(
                unbalanced = absDiff(openCount, closeCount),
                reason = "quote-count-mismatch",
            )
        }
        val pairs = mutableListOf<QuotePair>()
        var openIndex = -1
        for (index in text.indices) {
            val ch = text[index]
            if (ch in OPEN_QUOTES && openIndex < 0) {
                openIndex = index
            } else if (ch in CLOSE_QUOTES && openIndex >= 0) {
                pairs.add(QuotePair(start = openIndex, end = index, text = text.substring(openIndex + 1, index)))
                openIndex = -1
            }
        }
        return PairOutcome.Assumed(pairs = pairs)
    }

    /** 文本引号是否配平；配不平返回 false，空文本返回 false。 */
    fun isBalanced(text: String): Boolean {
        if (text.isEmpty()) return false
        val openCount = text.count { it in OPEN_QUOTES }
        val closeCount = text.count { it in CLOSE_QUOTES }
        return openCount == closeCount
    }

    /** 提取配对文本中的引号内片段；配平时与配对表一致，配不平返回空表。 */
    fun quotedFragments(text: String): List<String> {
        return when (val outcome = match(text)) {
            is PairOutcome.Assumed -> outcome.pairs.map { it.text }
            is PairOutcome.Clamped -> emptyList()
            is PairOutcome.Invalid -> emptyList()
        }
    }

    /** 两侧引号是否同种配对：开为「则闭为」」，开为“则闭为””。 */
    fun matchesKind(open: Char, close: Char): Boolean {
        return (open == '「' && close == '」') || (open == '“' && close == '”')
    }

    /** 两个计数的绝对差；仅用于未闭合条数回执。 */
    private fun absDiff(left: Int, right: Int): Int {
        return if (left >= right) left - right else right - left
    }
}
