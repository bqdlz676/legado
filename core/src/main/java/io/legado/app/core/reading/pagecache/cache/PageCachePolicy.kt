package io.legado.app.core.reading.pagecache.cache

import io.legado.app.core.reading.pagecache.key.PageKey

/**
 * 淘汰策略两档。
 *
 * - [PureLru]：纯最近最少使用，按最后访问时刻升序，最旧先淘汰。
 * - [NeighborWeighted]：当前页 [current] 的邻页（同章、页距 ≤ [neighborRadius]，
 *   含当前页本身）加权保留，即便较旧也排在非邻页之后淘汰；邻页之间仍按访问时刻定先后。
 *   邻页口径只认章内距离，跨章页一律按非邻页处理。
 */
enum class PageCachePolicy {
    PureLru,
    NeighborWeighted;

    /** 是否受邻页保护：同章且页距不超过半径；键非法或当前页非法返 false。 */
    fun isNeighbor(entry: PageEntry, current: PageKey, neighborRadius: Int): Boolean {
        if (!entry.key.valid || !current.valid) return false
        if (entry.key.chapter != current.chapter) return false
        val radius = neighborRadius.coerceAtLeast(0)
        return kotlin.math.abs(entry.key.page - current.page) <= radius
    }

    /**
     * 按「先淘汰」到「后淘汰」排序：返回表首位即首选受害者。
     * 邻页保护只在 [NeighborWeighted] 档生效；同组内最后访问时刻早者先出。
     */
    fun victimOrder(
        entries: List<PageEntry>,
        current: PageKey,
        neighborRadius: Int,
    ): List<PageEntry> {
        val comparator = Comparator<PageEntry> { x, y ->
            val xNeighbor = this == NeighborWeighted && isNeighbor(x, current, neighborRadius)
            val yNeighbor = this == NeighborWeighted && isNeighbor(y, current, neighborRadius)
            when {
                xNeighbor && !yNeighbor -> 1
                !xNeighbor && yNeighbor -> -1
                else -> x.lastAccessMs.compareTo(y.lastAccessMs)
            }
        }
        return entries.sortedWith(comparator)
    }
}
