package io.legado.app.core.stats.rank.view

/**
 * 分页结果：当前页行、总页数、是否还有下一页。
 *
 * 兜底口径：页宽非正回退默认页宽 [DEFAULT_PAGE_SIZE]；末页不足一页照出（不补空行、不
 * 丢弃）；页码小于 1 回第 1 页，大于总页数回末页；空榜总页数为 0。
 *
 * @param pageIndex 当前页码（1 起）。
 * @param rows 当前页行；末页不足一页时照实给出。
 * @param pageCount 总页数；空榜为 0。
 * @param hasMore 是否还有下一页。
 */
data class RankPage(
    val pageIndex: Int,
    val rows: List<RankRow>,
    val pageCount: Int,
    val hasMore: Boolean,
) {

    companion object {
        /** 页宽非法（≤0）时回退的默认每页行数。 */
        const val DEFAULT_PAGE_SIZE = 20

        /**
         * 按页宽与页码切片榜单。
         *
         * @param rows 已排序榜单行。
         * @param pageSize 每页行数；非正兜底 [DEFAULT_PAGE_SIZE]。
         * @param page 请求页码（1 起）；越界回退到首 / 末页。
         */
        fun paginate(rows: List<RankRow>, pageSize: Int, page: Int): RankPage {
            val size = if (pageSize > 0) pageSize else DEFAULT_PAGE_SIZE
            if (rows.isEmpty()) return RankPage(1, emptyList(), 0, false)

            val pageCount = (rows.size + size - 1) / size
            val safePage = when {
                page < 1 -> 1
                page > pageCount -> pageCount
                else -> page
            }
            val from = (safePage - 1) * size
            val to = minOf(from + size, rows.size)
            val slice = if (from >= rows.size) emptyList() else rows.subList(from, to).toList()
            return RankPage(safePage, slice, pageCount, safePage < pageCount)
        }
    }
}
