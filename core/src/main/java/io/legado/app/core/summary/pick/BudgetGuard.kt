package io.legado.app.core.summary.pick

import io.legado.app.core.summary.score.Sentence

/**
 * 字数预算守卫：在已选句子上按总字符数裁剪，超预算从尾部丢句，至少保留 1 句。
 */
object BudgetGuard {

    /**
     * maxChars <= 0 视为未设预算：保留全部句子，不做静默截断；
     * 总字数未超预算时原样返回；超预算时从尾部逐句丢弃，直至落入预算或只剩 1 句。
     * 只剩 1 句且仍超长也保留：摘要宁可超字也不能空。
     */
    fun trimToChars(picked: List<Sentence>, maxChars: Int): List<Sentence> {
        if (picked.isEmpty()) return emptyList()
        if (maxChars <= 0) return picked

        var total = picked.sumOf { it.text.length }
        if (total <= maxChars) return picked

        var keep = picked.size
        while (keep > 1) {
            total -= picked[keep - 1].text.length
            keep--
            if (total <= maxChars) break
        }
        return picked.subList(0, keep)
    }
}
