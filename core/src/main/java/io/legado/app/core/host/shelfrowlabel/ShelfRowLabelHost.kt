package io.legado.app.core.host.shelfrowlabel

import io.legado.app.core.host.shelfrowlabel.LabelMark
import io.legado.app.core.host.shelfrowlabel.LabelStage
import io.legado.app.core.host.shelfrowlabel.RowLabel
import io.legado.app.core.host.shelfrowlabel.RowLabelState
import io.legado.app.core.host.shelfrowlabel.ShelfRowLabelEvent
import io.legado.app.core.host.shelfrowlabel.ShelfRowLabelStats

/**
 * 书架行标状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [ShelfRowLabelEvent]，依据本包冻结的迁移规则产出下一个 [RowLabelState] 与
 * 显式 [LabelStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟。
 * 为什么这样做：排序去重、文本兜底与首行 / 可见行闸门判定收口在本类，接线侧只发事件
 * 不就地改状态，避免壳层各算一套；适用条件不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：labels 按 row 升序稳定排序，row < 0 丢弃计 dropped；
 * - 判据②：同 row 重复保留先到者，计 deduped；
 * - 判据③：text 空白用「其他」兜底，计 filled；
 * - 判据④：第 0 行恒为展开（不允许折叠首行），计 forcedOpen；
 * - 判据⑤：Toggle 到不存在 row 被拒，计 rejected；
 * - 判据⑥：visibleRows 钳到 [1, 200]，计 clamped；
 * - 判据⑦：Ready 常规；Degraded 有 dropped / deduped / filled / forcedOpen / clamped；
 *   Empty 无标签；Failed 保留位。
 *
 * 空态口径（D3/T2-a）：Empty 只由「尚无被接受落定事件」的显式交互标志判定，
 * 不用标签列表为空隐式判空；钳制 / 降级造成的 Degraded 不得被空态门控压成 Empty；
 * Reset 清交互标志与降级锁存。
 */
class ShelfRowLabelHost {

    /** 当前行标快照（不可变，外部只读）。 */
    var state: RowLabelState = RowLabelState(labels = emptyList(), visibleRows = DEFAULT_VISIBLE_ROWS)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LabelStage = LabelStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LabelMark = LabelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfRowLabelStats = ShelfRowLabelStats.Empty
        private set

    /** 是否已有被接受落定的事件；Empty 口径用交互标志，而非标签列表 == 0。 */
    private var interacted: Boolean = false

    /** 是否出现过降级标记；一旦出现持续保持 Degraded，Reset 才清。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: ShelfRowLabelEvent): RowLabelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfRowLabelEvent.DataReady -> onDataReady(event.list)
            is ShelfRowLabelEvent.Toggle -> onToggle(event.row)
            is ShelfRowLabelEvent.SetVisibleRows -> onSetVisibleRows(event.n)
            is ShelfRowLabelEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(list: List<RowLabel>): RowLabelState {
        val kept = mutableListOf<RowLabel>()
        val seen = mutableSetOf<Int>()
        var dropped = 0
        var deduped = 0
        var filled = 0
        var forcedOpen = 0
        for (item in list) {
            // 判据①：row < 0 丢弃。
            if (item.row < 0) {
                dropped += 1
                continue
            }
            // 判据②：同 row 重复保留先到者。
            if (!seen.add(item.row)) {
                deduped += 1
                continue
            }
            // 判据③：空白文本兜底为「其他」。
            val text = if (item.text.isBlank()) {
                filled += 1
                FALLBACK_TEXT
            } else {
                item.text
            }
            var collapsed = item.collapsed
            // 判据④：第 0 行恒为展开，不允许折叠首行。
            if (item.row == 0) {
                if (collapsed) {
                    forcedOpen += 1
                }
                collapsed = false
            }
            kept.add(RowLabel(row = item.row, text = text, collapsed = collapsed))
        }
        kept.sortBy { it.row }
        if (dropped + deduped + filled + forcedOpen > 0) {
            degradedSeen = true
        }
        if (kept.isNotEmpty()) {
            interacted = true
        }
        state = RowLabelState(labels = kept, visibleRows = state.visibleRows)
        lastMark = when {
            forcedOpen > 0 -> LabelMark.FORCED_OPEN
            filled > 0 -> LabelMark.FILLED
            deduped > 0 -> LabelMark.DEDUPED
            dropped > 0 -> LabelMark.DROPPED
            else -> LabelMark.PLAIN
        }
        stats = stats.copy(
            droppedCount = stats.droppedCount + dropped,
            dedupedCount = stats.dedupedCount + deduped,
            filledCount = stats.filledCount + filled,
            forcedOpenCount = stats.forcedOpenCount + forcedOpen,
        )
        refreshStage()
        return state
    }

    private fun onToggle(row: Int): RowLabelState {
        val idx = state.labels.indexOfFirst { it.row == row }
        // 判据⑤：Toggle 到不存在 row 被拒。
        if (idx < 0) {
            lastMark = LabelMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        interacted = true
        val existing = state.labels[idx]
        val nextCollapsed: Boolean
        if (row == 0) {
            // 判据④：首行恒展开，折叠意图被驳回。
            if (existing.collapsed) {
                degradedSeen = true
                stats = stats.copy(forcedOpenCount = stats.forcedOpenCount + 1)
            }
            nextCollapsed = false
            lastMark = LabelMark.FORCED_OPEN
        } else {
            nextCollapsed = !existing.collapsed
            lastMark = LabelMark.PLAIN
        }
        val nextLabels = state.labels.toMutableList()
        nextLabels[idx] = existing.copy(collapsed = nextCollapsed)
        state = state.copy(labels = nextLabels)
        refreshStage()
        return state
    }

    private fun onSetVisibleRows(n: Int): RowLabelState {
        // 判据⑥：visibleRows 钳到 [1, 200]。
        val next = n.coerceIn(VISIBLE_MIN, VISIBLE_MAX)
        val clamped = n < VISIBLE_MIN || n > VISIBLE_MAX
        interacted = true
        if (clamped) {
            degradedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = state.copy(visibleRows = next)
        lastMark = if (clamped) LabelMark.CLAMPED else LabelMark.PLAIN
        refreshStage()
        return state
    }

    private fun onReset(): RowLabelState {
        state = RowLabelState(labels = emptyList(), visibleRows = DEFAULT_VISIBLE_ROWS)
        interacted = false
        degradedSeen = false
        lastMark = LabelMark.PLAIN
        refreshStage()
        return state
    }

    /** 按交互标志与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            !interacted -> LabelStage.Empty
            degradedSeen -> LabelStage.Degraded
            else -> LabelStage.Ready
        }
    }

    companion object {
        /** 判据⑥：可见行数合法区间。 */
        const val VISIBLE_MIN: Int = 1
        const val VISIBLE_MAX: Int = 200

        /** 初始可见行数；复位后回到该值。 */
        const val DEFAULT_VISIBLE_ROWS: Int = 10

        /** 判据③：空白分组名兜底文案。 */
        const val FALLBACK_TEXT: String = "其他"
    }
}
