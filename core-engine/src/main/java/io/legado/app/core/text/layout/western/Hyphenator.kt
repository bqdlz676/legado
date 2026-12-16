package io.legado.app.core.text.layout.western

/**
 * 连字符断词：为一个西文词给出候选断点位置列表。
 *
 * 为什么只用字符规则、不上词典：本层不联网、不内置词表；规则只能看到元音 / 辅音
 * 分组，看不到真实音节。误断（把单音节词劈成两半）在整理本里比留空更刺眼，
 * 所以口径侧保守——宁少断不错断，拿不准的词宁可整词下推。
 *
 * 断点位置 [Int] 为半开上界：断在 `text[at-1]` 与 `text[at]` 之间，
 * 前缀 `text.substring(0, at)`，余下 `text.substring(at)`。
 */
object Hyphenator {

    /** 断点两侧最少保留的字母数；不足则该位置不成断点。 */
    const val MIN_SIDE: Int = 2

    private val VOWELS = setOf(
        'a', 'e', 'i', 'o', 'u', 'y',
        'A', 'E', 'I', 'O', 'U', 'Y',
    )

    /** 显式连字符：西文硬连字符与排版用短横 / 长横。 */
    private val HYPHENS = setOf('-', '–', '—')

    /**
     * 全部候选断点：显式连字符处优先排在前，其后是元音 / 辅音组规则断点。
     * 调用方在等宽取舍时，同宽优先取靠前（显式）断点。
     */
    fun candidates(text: String): List<Int> {
        if (text.length < MIN_SIDE * 2) return emptyList()
        val explicit = explicitHyphenBreaks(text)
        val rule = ruleBreaks(text, explicit.toSet())
        return explicit + rule
    }

    /** 显式连字符后断：连字符本身留在上一行行尾，下一行从其后首字母起。 */
    private fun explicitHyphenBreaks(text: String): List<Int> {
        val out = mutableListOf<Int>()
        text.forEachIndexed { index, c ->
            if (c in HYPHENS) {
                val at = index + 1
                val leftLetters = text.substring(0, index).count { it.isLetter() }
                if (at >= MIN_SIDE && text.length - at >= MIN_SIDE && leftLetters >= MIN_SIDE) {
                    out += at
                }
            }
        }
        return out
    }

    /** 规则断点：元音组与辅音组的交界处；两侧长度由 [MIN_SIDE] 卡死。 */
    private fun ruleBreaks(text: String, exclude: Set<Int>): List<Int> {
        val out = mutableListOf<Int>()
        for (at in MIN_SIDE..text.length - MIN_SIDE) {
            if (at in exclude) continue
            val prev = text[at - 1]
            val cur = text[at]
            if (prev.isLetter() && cur.isLetter() && charClass(prev) != charClass(cur)) {
                out += at
            }
        }
        return out
    }

    private fun charClass(c: Char): Int = if (c in VOWELS) 0 else 1
}
