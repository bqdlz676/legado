package io.legado.app.core.stats.rank.order

import io.legado.app.core.stats.rank.agg.BookStat

/**
 * 取前 N 名：N ≤ 0 返空；榜单不足 N 条时全给，不补空位、不造占位记录。
 *
 * 入参列表须已是 [RankOrder] 排好序的顺序；本件只做截断，不再二次排序。
 */
object RankTop {

    /**
     * @param stats 已排序榜单。
     * @param n 取前几条；≤0 一律返空列表。
     */
    fun top(stats: List<BookStat>, n: Int): List<BookStat> {
        if (n <= 0) return emptyList()
        return if (stats.size <= n) stats.toList() else stats.subList(0, n).toList()
    }
}
