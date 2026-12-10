package io.legado.app.core.host.tocsearch

import io.legado.app.core.host.tocsearch.TocRow
import io.legado.app.core.host.tocsearch.TocSearchEvent
import io.legado.app.core.host.tocsearch.TocSearchMark
import io.legado.app.core.host.tocsearch.TocSearchStage
import io.legado.app.core.host.tocsearch.TocSearchState
import io.legado.app.core.host.tocsearch.TocSearchStats

/**
 * 目录搜索状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 关键词 trim 后大小写不敏感包含匹配；空关键词清空命中；
 * - matched 为命中条目的 index 升序列表；命中后 cursor 初始为 0；
 * - Next 到末尾回绕到 0，Prev 到 0 回绕到末尾，均计 wrapped；
 * - 空 matched 时 Next / Prev 被拒计 rejected；
 * - 三态 Ready / Degraded(有 wrapped) / Empty(无目录) / Failed。
 *
 * 为什么这样做：匹配、回绕与游标规则收口在本类，壳层只发事件、不就地改快照；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 */
class TocSearchHost {

    /** 当前搜索快照（不可变，外部只读）。 */
    var state: TocSearchState = TocSearchState(emptyList(), "", emptyList(), -1)
        private set

    /** 宿主显式三态。 */
    var stage: TocSearchStage = TocSearchStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TocSearchMark = TocSearchMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocSearchStats = TocSearchStats.Empty
        private set

    /** 是否出现过回绕：Degraded 靠这个标志判。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TocSearchEvent): TocSearchState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TocSearchEvent.DataReady -> onDataReady(event.rows)
            is TocSearchEvent.Search -> onSearch(event.kw)
            TocSearchEvent.Next -> onNext()
            TocSearchEvent.Prev -> onPrev()
            TocSearchEvent.Clear -> onClear()
            TocSearchEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rows: List<TocRow>): TocSearchState {
        state = state.copy(rows = rows)
        refilter()
        lastMark = TocSearchMark.PLAIN
        lastHint = null
        recomputeStage()
        return state
    }

    private fun onSearch(kw: String): TocSearchState {
        state = state.copy(keyword = kw.trim())
        refilter()
        // 命中累计 = 各次 Search 命中条目数之和，而非搜索事件次数。
        stats = stats.copy(hitCount = stats.hitCount + state.matched.size)
        lastMark = TocSearchMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        recomputeStage()
        return state
    }

    private fun onNext(): TocSearchState {
        if (state.matched.isEmpty()) {
            lastMark = TocSearchMark.REJECTED
            lastHint = "EMPTY_MATCH"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        val last = state.matched.size - 1
        if (state.cursor >= last) {
            state = state.copy(cursor = 0)
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            degraded = true
            lastMark = TocSearchMark.WRAPPED
            lastHint = "WRAPPED"
        } else {
            state = state.copy(cursor = state.cursor + 1)
            lastMark = TocSearchMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        recomputeStage()
        return state
    }

    private fun onPrev(): TocSearchState {
        if (state.matched.isEmpty()) {
            lastMark = TocSearchMark.REJECTED
            lastHint = "EMPTY_MATCH"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        val last = state.matched.size - 1
        if (state.cursor <= 0) {
            state = state.copy(cursor = last)
            stats = stats.copy(wrappedCount = stats.wrappedCount + 1)
            degraded = true
            lastMark = TocSearchMark.WRAPPED
            lastHint = "WRAPPED"
        } else {
            state = state.copy(cursor = state.cursor - 1)
            lastMark = TocSearchMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        recomputeStage()
        return state
    }

    private fun onClear(): TocSearchState {
        state = state.copy(keyword = "", matched = emptyList(), cursor = -1)
        lastMark = TocSearchMark.PLAIN
        lastHint = null
        recomputeStage()
        return state
    }

    private fun onReset(): TocSearchState {
        state = TocSearchState(emptyList(), "", emptyList(), -1)
        degraded = false
        stage = TocSearchStage.Empty
        lastMark = TocSearchMark.PLAIN
        lastHint = null
        return state
    }

    /** 按当前 keyword 重算 matched 与初始游标；DataReady 后也复用本口径。 */
    private fun refilter() {
        val needle = state.keyword.lowercase()
        val hits = if (needle.isEmpty()) {
            emptyList()
        } else {
            state.rows
                .filter { it.title.lowercase().contains(needle) }
                .map { it.index }
                .sorted()
        }
        state = state.copy(matched = hits, cursor = if (hits.isEmpty()) -1 else 0)
    }

    private fun recomputeStage() {
        stage = when {
            state.rows.isEmpty() -> TocSearchStage.Empty
            degraded -> TocSearchStage.Degraded
            else -> TocSearchStage.Ready
        }
    }
}
