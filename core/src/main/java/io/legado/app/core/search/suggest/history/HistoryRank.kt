package io.legado.app.core.search.suggest.history

/**
 * 历史排序：次数降序 → 时刻降序 → 关键词字典序，全序可复现。
 *
 * 为什么三层 tie-break 钉死：只按次数会让老常搜词长期占位，只按时刻会让偶发新词顶上来；
 * 次数抬常搜、时刻抬新近，最后一层字典序保证同分同时刻结果仍逐字段一致，同输入两次排序
 * 输出完全相同，可复现、可回放。
 */
object HistoryRank {

    /**
     * 按全序排序返回新表；不改入参。
     * 排序键：[HistoryEntry.hits] 降序 → [HistoryEntry.lastUsedAtMs] 降序 → [HistoryEntry.keyword] 字典序升序。
     */
    fun rank(entries: List<HistoryEntry>): List<HistoryEntry> =
        entries.sortedWith(
            compareByDescending<HistoryEntry> { it.hits }
                .thenByDescending { it.lastUsedAtMs }
                .thenBy { it.keyword },
        )
}
