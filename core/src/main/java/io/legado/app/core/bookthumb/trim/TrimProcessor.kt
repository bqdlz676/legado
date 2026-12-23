package io.legado.app.core.bookthumb.trim

/**
 * 裁切流程：先裁首尾空白，再裁首尾标点；成对引号整体保留；全裁空回退原句。
 *
 * 为什么独立成件：裁切顺序与回退兜底是规则主体，引号判定交给 [QuoteGuard]；
 * 本件可单独反例测试「空白、孤立标点、成对引号、全裁空」四类工况。纯函数，
 * 不就地改动入参，不读时钟 / 随机 / 平台类型。
 */
internal object TrimProcessor {

    /** 可裁掉的首尾标点：句读、停顿、连接符与省略号；引号不在此表，走 [QuoteGuard] 口径。 */
    private val stripPunct = setOf(
        '，', '。', '！', '？', '；', '：', '、', '…', '—', '·', '～',
        ',', '.', '!', '?', ';', ':', '-', '~',
        '《', '》', '〈', '〉', '（', '）', '(', ')', '【', '】', '[', ']',
    )

    /**
     * 跑一遍裁切并出结果。
     *
     * 顺序固定：① 裁首尾空白 → ② 成对引号判定：配对成立则保引号、裁内侧标点；
     * ③ 不配对则首尾孤立标点 / 单引号裁掉 → ④ 剩余为空则回退原句。顺序写死是
     * 为了同输入两次走同一分支，结果逐位一致。
     *
     * @param text 原文；非空（空态由门面件先行拦截）。
     */
    fun process(text: String): TrimOutcome {
        var lo = 0
        var hi = text.length
        var leadingStripped = 0
        var trailingStripped = 0

        // ① 首尾空白：含半角空格、制表、换行、回车与全角空格；先裁空白再裁标点，
        // 因为空白与标点叠在同一端时，标点判定必须落在非空白字符上。
        while (lo < hi && isBlankSpace(text[lo])) { lo++; leadingStripped++ }
        while (hi > lo && isBlankSpace(text[hi - 1])) { hi--; trailingStripped++ }

        var pairKept = false
        var unpairedQuoteStripped = false
        var pairInner: Pair<Int, Int>? = null

        if (lo < hi && QuoteGuard.isOpenQuote(text[lo]) &&
            QuoteGuard.isCloseQuote(text[hi - 1]) &&
            QuoteGuard.matchingClose(text[lo]) == text[hi - 1]
        ) {
            // ② 成对引号成立：引号本体保留在成品两端，只裁引号内侧靠近两端的标点。
            pairKept = true
            val quoteLo = lo
            val quoteHi = hi
            var innerLo = lo + 1
            var innerHi = hi - 1
            while (innerLo < innerHi && stripPunct.contains(text[innerLo])) innerLo++
            while (innerHi > innerLo && stripPunct.contains(text[innerHi - 1])) innerHi--
            leadingStripped += innerLo - (quoteLo + 1)
            trailingStripped += (quoteHi - 1) - innerHi
            pairInner = innerLo to innerHi
            lo = quoteLo
            hi = quoteHi
        } else {
            // ③ 无成对引号：首尾孤立标点一律裁掉；落在端点的单引号也算孤立，裁掉并留痕。
            while (lo < hi && (stripPunct.contains(text[lo]) || QuoteGuard.isOpenQuote(text[lo]) ||
                QuoteGuard.isCloseQuote(text[lo]))
            ) {
                if (QuoteGuard.isOpenQuote(text[lo]) || QuoteGuard.isCloseQuote(text[lo])) {
                    unpairedQuoteStripped = true
                }
                lo++
                leadingStripped++
            }
            while (hi > lo && (stripPunct.contains(text[hi - 1]) || QuoteGuard.isOpenQuote(text[hi - 1]) ||
                QuoteGuard.isCloseQuote(text[hi - 1]))
            ) {
                if (QuoteGuard.isOpenQuote(text[hi - 1]) || QuoteGuard.isCloseQuote(text[hi - 1])) {
                    unpairedQuoteStripped = true
                }
                hi--
                trailingStripped++
            }
        }

        // 成对引号：成品 = 左引号 + 裁切后的内侧 + 右引号；非成对仍按外层区间截取。
        val trimmed = pairInner?.let { (innerLo, innerHi) ->
            text[lo] + text.substring(innerLo, innerHi) + text[hi - 1]
        } ?: text.substring(lo, hi)

        // ④ 全裁空兜底：原句被裁到只剩空白 / 标点时，回退未裁切原句，不出空串缩略；
        // 适用条件是裁切后成品空白，避免上层拿到不可读的空预览。
        if (trimmed.isBlank()) {
            return TrimOutcome(
                text = text,
                leadingStripped = leadingStripped,
                trailingStripped = trailingStripped,
                quoteState = TrimQuoteState.NONE,
                fallback = true,
            )
        }

        val state = when {
            pairKept -> TrimQuoteState.PAIRED_KEPT
            unpairedQuoteStripped -> TrimQuoteState.UNPAIRED_STRIPPED
            else -> TrimQuoteState.NONE
        }
        return TrimOutcome(
            text = trimmed,
            leadingStripped = leadingStripped,
            trailingStripped = trailingStripped,
            quoteState = state,
            fallback = false,
        )
    }

    /** 空白判定：中文排版常见空白字符一并纳入；全角空格在书摘缩略里同样应被裁。 */
    private fun isBlankSpace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u3000'
}
