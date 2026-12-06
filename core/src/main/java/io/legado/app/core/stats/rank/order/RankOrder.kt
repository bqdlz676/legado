package io.legado.app.core.stats.rank.order

import io.legado.app.core.stats.rank.agg.BookStat

/**
 * 排行排序：按依据降序 → 最后阅读时刻降序 → 书 id 字典序兜底。
 *
 * 三层兜底保证全序可复现：主档并列时比最近阅读时刻（越新越靠前），时刻仍并列时按书 id
 * 字典序升序兜底；任意两条不同书记录在同一份输入下排序结果恒定，不依赖入参先后。
 */
object RankOrder {

    /**
     * 单条比较；出口为负 / 零 / 正，与 [Comparator] 口径一致。
     */
    fun compare(a: BookStat, b: BookStat, key: RankKey): Int {
        val byMeasure = key.measureOf(b).compareTo(key.measureOf(a))
        if (byMeasure != 0) return byMeasure
        val byTime = b.lastReadMs.compareTo(a.lastReadMs)
        if (byTime != 0) return byTime
        return a.bookId.compareTo(b.bookId)
    }

    /**
     * 出口按 [key] 降序的新列表；空输入返回空列表。
     */
    fun sorted(stats: List<BookStat>, key: RankKey): List<BookStat> =
        stats.sortedWith { a, b -> compare(a, b, key) }
}
