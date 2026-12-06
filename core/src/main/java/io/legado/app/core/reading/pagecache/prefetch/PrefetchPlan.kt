package io.legado.app.core.reading.pagecache.prefetch

import io.legado.app.core.reading.pagecache.key.PageKey

/**
 * 预取计划：由当前页与翻页方向排出预取序。
 *
 * 〔口径〕
 * - 默认正向 3 页（current+1 … +3）、反向 1 页（current−1）；边界不足时缺页直接跳过，
 *   不跨章补远端：章尾不回上一章尾页凑数，章首不取下一章首页凑数。
 * - 随翻页方向定优先级：本次往哪翻，哪一侧邻页 [PrefetchPriority.HIGH]，另一侧 NORMAL。
 * - 回表顺序：正向由近及远在前，反向在后；中心页本身不预取。
 * - 空拓扑（pagesInChapter ≤ 0）/ 非法中心返空表；计数负值夹到 0。
 */
object PrefetchPlan {
    const val DEFAULT_FORWARD = 3
    const val DEFAULT_BACKWARD = 1

    fun plan(
        current: PageKey,
        direction: PrefetchDirection,
        pagesInChapter: Int,
        forwardCount: Int = DEFAULT_FORWARD,
        backwardCount: Int = DEFAULT_BACKWARD,
    ): List<PrefetchRequest> {
        if (!current.valid || pagesInChapter <= 0) return emptyList()
        val forward = forwardCount.coerceAtLeast(0)
        val backward = backwardCount.coerceAtLeast(0)
        val out = ArrayList<PrefetchRequest>()

        val forwardPriority = if (direction == PrefetchDirection.FORWARD) {
            PrefetchPriority.HIGH
        } else {
            PrefetchPriority.NORMAL
        }
        val backwardPriority = if (direction == PrefetchDirection.BACKWARD) {
            PrefetchPriority.HIGH
        } else {
            PrefetchPriority.NORMAL
        }

        for (step in 1..forward) {
            val page = current.page + step
            if (page >= pagesInChapter) break // 章尾边界不足，不补远端
            val key = PageKey.of(current.chapter, page)
            PrefetchRequest.of(key, PrefetchDirection.FORWARD, forwardPriority)?.let { out.add(it) }
        }
        for (step in 1..backward) {
            val page = current.page - step
            if (page < 0) break // 章首边界不足，不补远端
            val key = PageKey.of(current.chapter, page)
            PrefetchRequest.of(key, PrefetchDirection.BACKWARD, backwardPriority)?.let { out.add(it) }
        }
        return out
    }
}
