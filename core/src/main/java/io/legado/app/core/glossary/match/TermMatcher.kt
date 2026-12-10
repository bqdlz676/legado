package io.legado.app.core.glossary.match

import io.legado.app.core.glossary.term.TermEntry

/**
 * 正文匹配：在一段文本中贪心找出所有词条命中区间。
 * 适用条件：按词面原样子串匹配；长词优先、非重叠贪心，结果按 start 升序返回。
 */
object TermMatcher {

    fun findAll(text: String, terms: List<TermEntry>): List<MatchRange> {
        // 空词直接剔除：空串 indexOf 恒为 0，不跳过会造成死循环。
        val candidates = terms
            .map { it to it.word }
            .filter { (_, word) -> word.isNotBlank() }
            // 词长降序：长词先占位置，避免「中华人民共和国」被「中华」先吃掉。
            .sortedByDescending { (_, word) -> word.length }

        val occupied = BooleanArray(text.length)
        val ranges = mutableListOf<MatchRange>()

        for ((entry, word) in candidates) {
            var index = text.indexOf(word)
            while (index >= 0) {
                val end = index + word.length
                // 非重叠贪心：区间内任一位置已被占用则跳过该命中。
                if ((index until end).none { occupied[it] }) {
                    for (p in index until end) occupied[p] = true
                    ranges.add(MatchRange(index, end, entry.id))
                }
                index = text.indexOf(word, index + 1)
            }
        }
        // 结果按 start 升序，便于后续上下文截取与卡片排序展示。
        return ranges.sortedBy { it.start }
    }
}
