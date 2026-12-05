package io.legado.app.core.host.searchresult

import io.legado.app.core.host.searchresult.BookGroup
import io.legado.app.core.host.searchresult.Hit
import io.legado.app.core.host.searchresult.ResultEvent
import io.legado.app.core.host.searchresult.ResultMark
import io.legado.app.core.host.searchresult.ResultStage
import io.legado.app.core.host.searchresult.ResultState
import io.legado.app.core.host.searchresult.SearchResultStats

/**
 * 搜索结果分组与分页状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §3 判据）：
 * - 组内按 (chapterIndex, offset) 升序；组间按命中数降序、同数按 bookId 字典序，
 *   排序键显式给出，不依赖 map 迭代顺序；
 * - 每页 [DEFAULT_PAGE_SIZE] 条；NextPage 仅在 hasMore 时推进，到底不动并记 REJECTED；
 * - expanded 只存显式展开的 bookId，分组重算后保留已有展开项；
 * - chapterIndex / offset 为负的命中丢弃并计 invalid，不抛异常；
 * - 零命中为 Empty、hasMore=false、原因码 [REASON_NO_HITS]；DataMissing 为 Failed；
 * - bookId+chapterIndex+offset 全同的重复投递只留一条，计 deduped。
 */
class SearchResultHost {

    /** 当前结果分页快照（不可变，外部只读）。 */
    var state: ResultState = ResultState(
        groups = emptyList(),
        expanded = emptySet(),
        page = 0,
        pageSize = DEFAULT_PAGE_SIZE,
        hasMore = false,
    )
        private set

    /** 宿主显式四态。 */
    var stage: ResultStage = ResultStage.Empty
        private set

    /** Empty / Failed 携带的原因码；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ResultMark = ResultMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SearchResultStats = SearchResultStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ResultEvent): ResultState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ResultEvent.DataReady -> onDataReady(event.hits, event.titles)
            is ResultEvent.DataMissing -> onDataMissing(event.reason)
            is ResultEvent.Expand -> onExpand(event.bookId)
            is ResultEvent.Collapse -> onCollapse(event.bookId)
            ResultEvent.NextPage -> onNextPage()
            ResultEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(hits: List<Hit>, titles: Map<String, String>): ResultState {
        var invalid = 0
        var deduped = 0
        val seen = mutableSetOf<Triple<String, Int, Int>>()
        val cleaned = mutableListOf<Hit>()

        for (hit in hits) {
            if (hit.chapterIndex < 0 || hit.offset < 0) {
                invalid += 1
                continue
            }
            val key = Triple(hit.bookId, hit.chapterIndex, hit.offset)
            if (!seen.add(key)) {
                deduped += 1
                continue
            }
            cleaned.add(hit)
        }

        val grouped = LinkedHashMap<String, MutableList<Hit>>()
        for (hit in cleaned) {
            grouped.getOrPut(hit.bookId) { mutableListOf() }.add(hit)
        }

        val groups = grouped.map { (bookId, list) ->
            val sortedHits = list.sortedWith(compareBy({ it.chapterIndex }, { it.offset }))
            BookGroup(
                bookId = bookId,
                title = titles[bookId] ?: bookId,
                hits = sortedHits,
            )
        }.sortedWith(
            compareByDescending<BookGroup> { it.hits.size }
                .thenBy { it.bookId },
        )

        val total = groups.sumOf { it.hits.size }
        val keptExpanded = state.expanded
        var page = state.page
        val maxPage = if (total == 0) 0 else ((total - 1) / state.pageSize)
        if (page > maxPage) page = 0
        val hasMore = (page + 1) * state.pageSize < total

        state = state.copy(
            groups = groups,
            expanded = keptExpanded,
            page = page,
            hasMore = hasMore,
        )

        stage = when {
            total == 0 -> ResultStage.Empty
            invalid > 0 -> ResultStage.Degraded
            else -> ResultStage.Ready
        }
        reason = if (total == 0) REASON_NO_HITS else null
        lastMark = when {
            deduped > 0 -> ResultMark.DEDUPED
            invalid > 0 -> ResultMark.INVALID
            else -> ResultMark.FILLED
        }
        lastHint = null
        stats = stats.copy(
            invalidCount = stats.invalidCount + invalid,
            dedupedCount = stats.dedupedCount + deduped,
            successCount = stats.successCount + 1,
        )
        return state
    }

    private fun onDataMissing(reason: String): ResultState {
        this.reason = reason
        stage = ResultStage.Failed
        lastMark = ResultMark.PLAIN
        lastHint = null
        return state
    }

    private fun onExpand(bookId: String): ResultState {
        state = state.copy(expanded = state.expanded + bookId)
        lastMark = ResultMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onCollapse(bookId: String): ResultState {
        state = state.copy(expanded = state.expanded - bookId)
        lastMark = ResultMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onNextPage(): ResultState {
        if (!state.hasMore) {
            lastMark = ResultMark.REJECTED
            lastHint = "NO_MORE"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        state = state.copy(page = state.page + 1)
        val total = state.groups.sumOf { it.hits.size }
        state = state.copy(hasMore = (state.page + 1) * state.pageSize < total)
        lastMark = ResultMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): ResultState {
        state = ResultState(
            groups = emptyList(),
            expanded = emptySet(),
            page = 0,
            pageSize = state.pageSize,
            hasMore = false,
        )
        stage = ResultStage.Empty
        reason = null
        lastMark = ResultMark.PLAIN
        lastHint = null
        return state
    }

    companion object {
        /** 默认每页条数。 */
        const val DEFAULT_PAGE_SIZE: Int = 20

        /** 零命中可读原因码。 */
        const val REASON_NO_HITS: String = "NO_HITS"
    }
}
