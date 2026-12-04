package io.legado.app.core.text.layout.verse

/**
 * 韵文统计：各体裁数量、片数、最长句字数、跨页片次数、回落普通正文条数。
 * 纯计数器汇总，不复制行内容；供自检与上层看板对账。
 *
 * @property kindCounts 各 [VerseKind] 条数，序按枚举登记。
 * @property stanzaCount 全部片数（跨诗累加）。
 * @property longestLineChars 最长一句的实字数（去标点）。
 * @property stanzaSplitCount 标 [VerseStanza.stanzaSplit] 的片数（超页高跨页降级）。
 * @property fallbackPlainCount 判为未知、回落普通正文排版的条数。
 */
data class VerseStats(
    val kindCounts: Map<VerseKind, Int>,
    val stanzaCount: Int,
    val longestLineChars: Int,
    val stanzaSplitCount: Int,
    val fallbackPlainCount: Int,
) {

    companion object {
        /** 空统计：全零、空映射，避免 0 被误读成「第 0 首有内容」。 */
        val Empty: VerseStats = VerseStats(emptyMap(), 0, 0, 0, 0)

        /** 单首汇总。 */
        fun of(verse: Verse): VerseStats = ofMany(listOf(verse))

        /** 批量汇总：单趟遍历，累加计数器；不改动入参模型。 */
        fun ofMany(verses: List<Verse>): VerseStats {
            val kindCounts = mutableMapOf<VerseKind, Int>()
            var stanzaCount = 0
            var longest = 0
            var split = 0
            var fallback = 0
            for (v in verses) {
                kindCounts[v.kind] = (kindCounts[v.kind] ?: 0) + 1
                stanzaCount += v.stanzas.size
                for (stanza in v.stanzas) {
                    if (stanza.stanzaSplit) split += 1
                    for (line in stanza.lines) {
                        longest = maxOf(longest, contentLength(line))
                    }
                }
                if (v.fallbackToPlain) fallback += 1
            }
            return VerseStats(
                kindCounts = kindCounts,
                stanzaCount = stanzaCount,
                longestLineChars = longest,
                stanzaSplitCount = split,
                fallbackPlainCount = fallback,
            )
        }

        /** 从排版结果汇总跨页片次数；片标记由分页器回写在模型片上。 */
        fun splitCountOf(layout: VerseLayoutResult): Int =
            layout.verse.stanzas.count { it.stanzaSplit }
    }
}
