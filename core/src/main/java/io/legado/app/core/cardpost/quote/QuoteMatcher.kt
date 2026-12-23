package io.legado.app.core.cardpost.quote

/**
 * 引文裁切 · 配对引号区间识别纯函数（纯 JVM）。
 * 为什么需要独立识别：裁切规则要求「保留完整引号对内文本」——切点若落在一对引号内部，
 * 须整对回退；本件只负责把原文中已成对闭合的引号区间标出来，回退决策归 [QuoteCutter]。
 */
object QuoteMatcher {

    /**
     * 枚举原文中所有已配对闭合的引号区间。
     * 口径：开引号向后找首个配对闭引号即成对；未找到闭引号的开引号不产区间
     * （半开引号本就不完整，回退规则按无区间处理，不误伤）。
     * @return 区间列表，按原文先后顺序；[QuoteSpan.openIndex] 为开引号下标，[QuoteSpan.closeIndex] 为闭引号下标。
     */
    fun matchedSpans(text: String): List<QuoteSpan> {
        val spans = ArrayList<QuoteSpan>()
        var i = 0
        while (i < text.length) {
            val close = QuoteRules.QUOTE_PAIRS[text[i]]
            if (close != null) {
                val closeIndex = text.indexOf(close, i + 1)
                if (closeIndex >= 0) {
                    spans.add(
                        QuoteSpan(
                            openIndex = i,
                            closeIndex = closeIndex,
                            innerStart = i + 1,
                            innerEnd = closeIndex,
                        ),
                    )
                    // 成对区间内不再二次扫描：嵌套引号归上层排版，本件只保最外层整对。
                    i = closeIndex + 1
                } else {
                    i++
                }
            } else {
                i++
            }
        }
        return spans
    }
}

/**
 * 一对配对引号的区间下标（不可变；下标按原文 char 索引）。
 * @param openIndex 开引号下标。
 * @param closeIndex 闭引号下标。
 * @param innerStart 引号对内文本起点（开引号后一位）。
 * @param innerEnd 引号对内文本终点（闭引号下标，不含）。
 */
data class QuoteSpan(
    val openIndex: Int,
    val closeIndex: Int,
    val innerStart: Int,
    val innerEnd: Int,
)
