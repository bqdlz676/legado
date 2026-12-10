package io.legado.app.ui.main.search

/**
 * 搜索历史条目（纯 JVM 值对象，与 Room 实体解耦，便于单测）。
 */
data class SearchHistoryEntry(
    val word: String,
    val lastUseTime: Long,
)

/**
 * 搜索历史上限（纯 JVM）。
 *
 * 为什么要有上限：`search_keywords` 表只增不删，长期使用会无界增长——
 * 二阶是历史面板越拉越长（前 3 条之外全是几个月前的一次性词），
 * 三阶是 DAO 的 `SELECT *` 与面板首屏映射都跟着表大小线性变慢，清理成本却在用户身上。
 *
 * 口径：
 *  - 上限 12 条，与面板首屏一屏可读完的条数一致（任务书给定，不自行改数）；
 *  - 淘汰按 `lastUseTime` 最旧优先，**不按 usage**：用户的长期高频词不该被一次新搜索挤掉，
 *    而「很久没再用过」的词才是真的可以从眼前消失的；
 *  - 同刻时间的并列按词序稳定淘汰，保证同样输入永远得到同样结果（可单测、可复现）。
 */
object SearchHistoryLimit {

    /** 保留条数上限。 */
    const val MAX: Int = 12

    /**
     * 算出应当删除的词。
     *
     * @param entries 当前表内全部条目
     * @param max 保留条数（默认 [MAX]）
     * @return 需要从表里删除的词（按淘汰顺序，最旧在前）；未超上限时返回空表
     */
    fun overflow(entries: List<SearchHistoryEntry>, max: Int = MAX): List<String> {
        if (max <= 0) return entries.map { it.word }
        if (entries.size <= max) return emptyList()
        val survivors = entries
            .sortedWith(compareByDescending<SearchHistoryEntry> { it.lastUseTime }.thenBy { it.word })
            .take(max)
            .map { it.word }
            .toSet()
        return entries
            .asSequence()
            .filter { it.word !in survivors }
            .sortedWith(compareBy<SearchHistoryEntry> { it.lastUseTime }.thenBy { it.word })
            .map { it.word }
            .toList()
    }
}
