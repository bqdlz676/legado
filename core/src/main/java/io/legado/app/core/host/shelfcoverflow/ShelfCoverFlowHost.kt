package io.legado.app.core.host.shelfcoverflow

import io.legado.app.core.host.shelfcoverflow.CoverFlowEvent
import io.legado.app.core.host.shelfcoverflow.CoverItem
import io.legado.app.core.host.shelfcoverflow.CoverMark
import io.legado.app.core.host.shelfcoverflow.CoverStage
import io.legado.app.core.host.shelfcoverflow.CoverState
import io.legado.app.core.host.shelfcoverflow.ColumnCount

/**
 * 书架封面流布局状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：列数档位、可见区间与占位条目收口在本类统一迁移，接线侧只能发事件
 * 不能就地改列表，避免锚定位与可见区间在壳层各算一套；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 列数只允许 2 / 3，其它值回落三列并计 invalid；
 * - 封面缺失（coverPath == null）保留条目占格位，以占位项呈现，计 placeholder；
 * - 可见区间按默认 [ROWS_PER_SCREEN] 行 × 列数计算，越界钳制计 clamped；
 * - 切换列数锚定首个可见项 id 尽量不跳位，找不到则回到 0；
 * - 空表进 Empty；DataMissing 保留已有条目进 Failed，不清空；
 * - 三态 Ready / Degraded(有占位) / Empty / Failed。
 */
class ShelfCoverFlowHost {

    /** 当前布局快照（不可变，外部只读）。 */
    var state: CoverState = CoverState(
        items = emptyList(),
        columns = ColumnCount.THREE,
        visibleRange = 0..-1,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CoverStage = CoverStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CoverMark = CoverMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfCoverFlowStats = ShelfCoverFlowStats.Empty
        private set

    /** Host 内部可变条目列表，对外只经快照读出。 */
    private var items: List<CoverItem> = emptyList()

    /** 当前列数档位（内部可变）。 */
    private var columns: ColumnCount = ColumnCount.THREE

    /** 当前首个可见条目下标。 */
    private var firstVisible: Int = 0

    /** 当前可见区间（内部可变）。 */
    private var visibleRange: IntRange = 0..-1

    /** 封面缺失占位条目数。 */
    private var placeholderCount: Int = 0

    /** DataMissing 落定的 Failed 标记，直到下一次 DataReady 才解除。 */
    private var failedSticky: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: CoverFlowEvent): CoverState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CoverFlowEvent.DataReady -> onDataReady(event.items)
            is CoverFlowEvent.DataMissing -> onDataMissing(event.reason)
            is CoverFlowEvent.SetColumns -> onSetColumns(event.n)
            is CoverFlowEvent.ScrollTo -> onScrollTo(event.firstVisible)
        }
    }

    private fun onDataReady(items: List<CoverItem>): CoverState {
        failedSticky = false
        if (items.isEmpty()) {
            this.items = emptyList()
            firstVisible = 0
            placeholderCount = 0
            visibleRange = 0..-1
            stage = CoverStage.Empty
            reason = null
            lastMark = CoverMark.EMPTY
            lastHint = "empty-list"
            return snapshot()
        }
        this.items = items
        placeholderCount = items.count { it.coverPath == null }
        stats = stats.copy(placeholderCount = placeholderCount)
        firstVisible = 0
        recomputeRange()
        stage = if (placeholderCount > 0) CoverStage.Degraded else CoverStage.Ready
        reason = null
        lastMark = if (placeholderCount > 0) CoverMark.PLACEHOLDER else CoverMark.PLAIN
        lastHint = null
        return snapshot()
    }

    private fun onDataMissing(reason: String): CoverState {
        // 判据⑤：保留已有条目不清空；落 Failed 并记一次拒收。
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        failedSticky = true
        this.reason = reason
        stage = CoverStage.Failed
        lastMark = CoverMark.FAILED
        lastHint = reason
        recomputeRange()
        return snapshot()
    }

    private fun onSetColumns(n: Int): CoverState {
        val anchorId = items.getOrNull(firstVisible)?.id
        val invalid = n != 2 && n != 3
        val target = when (n) {
            2 -> ColumnCount.TWO
            3 -> ColumnCount.THREE
            else -> ColumnCount.THREE
        }
        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CoverMark.INVALID
            lastHint = "invalid-columns-$n"
        }
        columns = target
        // 判据④：锚定首个可见项 id；找不到则回到 0。
        val anchorIndex = items.indexOfFirst { it.id == anchorId }
        firstVisible = if (anchorIndex >= 0) anchorIndex else 0
        recomputeRange()
        if (!invalid) lastMark = CoverMark.PLAIN
        refreshStage()
        return snapshot()
    }

    private fun onScrollTo(firstVisible: Int): CoverState {
        if (items.isEmpty()) {
            this.firstVisible = 0
            visibleRange = 0..-1
            lastMark = CoverMark.EMPTY
            lastHint = "empty-list"
            return snapshot()
        }
        val maxIndex = items.lastIndex
        val outOfBounds = firstVisible < 0 || firstVisible > maxIndex
        this.firstVisible = firstVisible.coerceIn(0, maxIndex)
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = CoverMark.CLAMPED
            lastHint = "scroll-clamped"
        } else {
            lastMark = CoverMark.PLAIN
            lastHint = null
        }
        recomputeRange()
        return snapshot()
    }

    /** 按 行数 × 列数 重算可见区间；空表为 0..-1。 */
    private fun recomputeRange() {
        if (items.isEmpty()) {
            visibleRange = 0..-1
            return
        }
        val maxIndex = items.lastIndex
        val start = firstVisible.coerceIn(0, maxIndex)
        val slots = ROWS_PER_SCREEN * columnSlots(columns)
        val end = minOf(start + slots - 1, maxIndex)
        visibleRange = start..end
    }

    /** 按累计口径刷新宿主状态；Failed 粘滞到下一次 DataReady。 */
    private fun refreshStage() {
        if (failedSticky) {
            stage = CoverStage.Failed
            return
        }
        stage = when {
            items.isEmpty() -> CoverStage.Empty
            placeholderCount > 0 -> CoverStage.Degraded
            else -> CoverStage.Ready
        }
    }

    private fun snapshot(): CoverState {
        state = CoverState(items = items, columns = columns, visibleRange = visibleRange)
        return state
    }

    private fun columnSlots(count: ColumnCount): Int = when (count) {
        ColumnCount.TWO -> 2
        ColumnCount.THREE -> 3
    }

    companion object {
        /** 默认可见行数：可见区间 = 行数 × 列数。 */
        const val ROWS_PER_SCREEN: Int = 6
    }
}
