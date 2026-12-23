package io.legado.app.core.search.orchestra.view

/**
 * 一页编排结果（不可变，泛型承载条目本体）。
 *
 * @param items 本页条目；末页不足一页照出剩余全部，不补空条
 * @param pageIndex 实际页码（0 起始；越界页码已夹取到合法区间）
 * @param pageSize 实际页宽；入参 ≤ 0 兜底为 1
 * @param total 分页前总条数
 * @param totalPages 总页数；总条数为 0 时为 0
 * @param hasMore 本页之后是否还有页
 */
data class HitPageResult<T>(
    val items: List<T>,
    val pageIndex: Int,
    val pageSize: Int,
    val total: Int,
    val totalPages: Int,
    val hasMore: Boolean,
)

/**
 * 结果分页（纯函数）：每页条数与总页数由总条数和页宽算出；末页不足一页照出。
 *
 * 〔口径〕pageSize ≤ 0 兜底为 1（0 / 负值一条也留不下，按最小合法页宽处理）；pageIndex
 * 越界夹取到 [0, totalPages - 1]；空列表总页数为 0，页码夹为 0，本页为空且 hasMore = false。
 *
 * 〔边界〕纯函数同参同果；不改写入参；不读时钟 / IO / 随机。
 */
object HitPage {

    fun <T> paginate(items: List<T>, pageIndex: Int, pageSize: Int): HitPageResult<T> {
        val size = if (pageSize <= 0) 1 else pageSize
        val total = items.size
        val totalPages = if (total == 0) 0 else (total + size - 1) / size
        val index = if (totalPages == 0) 0 else pageIndex.coerceIn(0, totalPages - 1)

        val from = index * size
        val to = minOf(from + size, total)
        val slice = if (from >= total) emptyList() else items.subList(from, to).toList()

        return HitPageResult(
            items = slice,
            pageIndex = index,
            pageSize = size,
            total = total,
            totalPages = totalPages,
            hasMore = index + 1 < totalPages,
        )
    }
}
