package io.legado.app.core.text.layout.searchhit

/**
 * 命中结果分页：把全量命中列表按页大小切片，供结果列表懒加载。
 *
 * 为什么独立成件：全书命中可能上千处，一次性全量渲染会拖慢列表；本件只做纯分页
 * 计算（第几页取哪一段、共几页），不持有滚动状态、不做排序与去重。
 *
 * 〔越界口径〕页大小 ≤0 回落默认值并标 [PageOutcome.clamped]；页下标为负或超过
 * 末页下标时返回空页并标 [PageOutcome.outOfRange]，不抛异常、不回绕到首页。
 */
object HitPage {

    /** 默认页大小：调用方传 0 或负时回落这么多条。 */
    const val DEFAULT_PAGE_SIZE: Int = 20

    /**
     * 一页结果：本页命中 + 分页口径留痕。
     *
     * @property hits 本页命中；越界页恒为空列表。
     * @property pageIndex 请求的页下标（0 起始），原样回传便于上层对账。
     * @property totalPages 总页数；空命中列表为 0。
     * @property effectivePageSize 实际生效的页大小（回落默认后的值）。
     * @property clamped 页大小 ≤0，已回落 [DEFAULT_PAGE_SIZE]。
     * @property outOfRange 页下标越界（负下标或 ≥ 总页数）。
     */
    data class PageOutcome(
        val hits: List<Hit>,
        val pageIndex: Int,
        val totalPages: Int,
        val effectivePageSize: Int,
        val clamped: Boolean,
        val outOfRange: Boolean,
    )

    /**
     * 取命中列表的第 [pageIndex] 页。
     *
     * @param hits 全量命中，顺序由扫描层给定，本件不重排。
     * @param pageSize 每页条数；≤0 回落 [DEFAULT_PAGE_SIZE]。
     * @param pageIndex 页下标（0 起始）；越界返回空页。
     */
    fun page(
        hits: List<Hit>,
        pageSize: Int,
        pageIndex: Int,
    ): PageOutcome {
        val clamped = pageSize <= 0
        val size = if (pageSize <= 0) DEFAULT_PAGE_SIZE else pageSize
        val totalPages = if (hits.isEmpty()) 0 else (hits.size + size - 1) / size
        val outOfRange = pageIndex < 0 || pageIndex >= totalPages

        if (outOfRange) {
            return PageOutcome(
                hits = emptyList(),
                pageIndex = pageIndex,
                totalPages = totalPages,
                effectivePageSize = size,
                clamped = clamped,
                outOfRange = true,
            )
        }

        val from = pageIndex * size
        val to = minOf(hits.size, from + size)
        return PageOutcome(
            hits = hits.subList(from, to),
            pageIndex = pageIndex,
            totalPages = totalPages,
            effectivePageSize = size,
            clamped = clamped,
            outOfRange = false,
        )
    }
}
