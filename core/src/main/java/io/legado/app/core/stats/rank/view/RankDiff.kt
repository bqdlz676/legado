package io.legado.app.core.stats.rank.view

import io.legado.app.core.stats.rank.agg.BookStat

/**
 * 两期排行差异：新进榜 / 掉榜 / 名次变化三类。
 *
 * 口径：以 bookId 对表。上期无、本期有 = 新进榜；上期有、本期无 = 掉榜；两期都在但名次
 * 不同 = 名次变化（含上升与下降，delta = 上期名次 - 本期名次，正为上升）。名次由入参列表
 * 下标 +1 得出；两期名单一致且名次一致时三类均空。
 *
 * @param entered 本期新进榜书目。
 * @param dropped 本期掉榜书目。
 * @param moved 两期都在但名次变化的书目。
 */
data class RankDiff(
    val entered: List<BookStat>,
    val dropped: List<BookStat>,
    val moved: List<Move>,
) {

    /**
     * 单本名次变化记录。
     *
     * @param bookId 书籍标识。
     * @param bookName 书名快照（取本期）。
     * @param fromRank 上期名次（1 起）。
     * @param toRank 本期名次（1 起）。
     * @param delta 名次变化量；正为上升，负为下降。
     */
    data class Move(
        val bookId: String,
        val bookName: String,
        val fromRank: Int,
        val toRank: Int,
        val delta: Int,
    )

    companion object {
        /**
         * 对两期已排序榜单做差异比对。
         */
        fun diff(prev: List<BookStat>, curr: List<BookStat>): RankDiff {
            val prevRank = prev.withIndex().associate { it.value.bookId to (it.index + 1) }
            val currRank = curr.withIndex().associate { it.value.bookId to (it.index + 1) }

            val entered = curr.filter { it.bookId !in prevRank }
            val dropped = prev.filter { it.bookId !in currRank }
            val moved = curr.mapNotNull { c ->
                val from = prevRank[c.bookId] ?: return@mapNotNull null
                val to = currRank[c.bookId] ?: return@mapNotNull null
                if (from == to) return@mapNotNull null
                Move(c.bookId, c.bookName, from, to, from - to)
            }
            return RankDiff(entered, dropped, moved)
        }
    }
}
