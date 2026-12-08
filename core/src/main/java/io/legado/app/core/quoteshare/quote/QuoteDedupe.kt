package io.legado.app.core.quoteshare.quote

/**
 * 引文去重：按归一化文本比对，保留首现卡片。
 * 归一规则：去首尾空白，内部连续空白（含换行/制表/全角空格）压成单个半角空格。
 */
object QuoteDedupe {

    /**
     * @return 去重后的卡片列表（保序）与被去重条数。
     */
    fun unique(cards: List<QuoteCard>): Pair<List<QuoteCard>, Int> {
        val seen = HashSet<String>()
        val result = ArrayList<QuoteCard>()
        var removed = 0
        for (card in cards) {
            val key = normalize(card.text)
            // 已出现过的归一文本判重；首现卡片原样保留，不改其原始空白排版。
            if (!seen.add(key)) {
                removed++
                continue
            }
            result.add(card)
        }
        return result to removed
    }

    /** 归一化：折叠内部空白，避免仅因排版空白差异把同一引文误判为不同条目。 */
    private fun normalize(text: String): String {
        val out = StringBuilder()
        var inGap = false
        for (ch in text) {
            if (isSpace(ch)) {
                inGap = true
                continue
            }
            if (inGap && out.isNotEmpty()) out.append(' ')
            out.append(ch)
            inGap = false
        }
        return out.toString()
    }

    /** 空白判定：覆盖半角空白、制表/换行及全角空格，口径与展示层一致。 */
    private fun isSpace(ch: Char): Boolean {
        return ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' ||
            ch == '\u000B' || ch == '\u000C' || ch == '\u3000'
    }
}
