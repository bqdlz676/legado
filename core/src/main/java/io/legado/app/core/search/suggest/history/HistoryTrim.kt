package io.legado.app.core.search.suggest.history

/**
 * 历史容量上限淘汰：超限淘汰最久未用；同一时刻按关键词字典序最前者先淘汰，保证确定性。
 *
 * 为什么淘汰键先时刻后字典序：超限时先保最近用过的；时刻相同（批量回灌 / 同批导入）时
 * 用字典序补全序，避免并列导致淘汰结果随输入顺序漂移。存活条目回 [HistoryRank] 全序，
 * 淘汰条目按淘汰先后出列，供留痕回查。
 */
object HistoryTrim {

    /** 淘汰结果：存活表（全序）+ 被淘汰表（淘汰先后）。 */
    data class TrimResult(
        val kept: List<HistoryEntry>,
        val evicted: List<HistoryEntry>,
    )

    /**
     * 按容量裁剪历史表。
     *
     * @param entries 待裁剪条目；内部按下标标识身份，重复词面也按各自条目参与淘汰
     * @param capacity 保留条数上限；≤ 0 一条不留，全部计入 evicted
     */
    fun trim(entries: List<HistoryEntry>, capacity: Int): TrimResult {
        if (capacity <= 0) return TrimResult(emptyList(), entries.toList())
        if (entries.size <= capacity) return TrimResult(entries.toList(), emptyList())

        val indexed = entries.withIndex().toList()
        val evictOrder = indexed.sortedWith(
            compareBy({ it.value.lastUsedAtMs }, { it.value.keyword }),
        )
        val evictedCount = entries.size - capacity
        val evictedIdx = evictOrder.take(evictedCount).map { it.index }.toSet()

        val kept = indexed.filter { it.index !in evictedIdx }.map { it.value }
        val evicted = evictOrder.take(evictedCount).map { it.value }
        return TrimResult(HistoryRank.rank(kept), evicted)
    }
}
