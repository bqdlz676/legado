package io.legado.app.core.host.chapterlistpane

import io.legado.app.core.host.chapterlistpane.ChapterMark
import io.legado.app.core.host.chapterlistpane.ChapterRow
import io.legado.app.core.host.chapterlistpane.ChapterListPaneStats
import io.legado.app.core.host.chapterlistpane.PaneEvent
import io.legado.app.core.host.chapterlistpane.PaneMark
import io.legado.app.core.host.chapterlistpane.PaneStage
import io.legado.app.core.host.chapterlistpane.PaneState

/**
 * 章节列表面板状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [PaneEvent]，依据本包冻结的迁移规则产出下一个 [PaneState] 与显式
 * [PaneStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，不持有平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 判据 ①：Jump 越界（<0 或 ≥size）被拒并计 rejected，选中索引不动；
 * - 判据 ②：MarkRead 置 READ，但 current 行 mark 恒为 CURRENT（优先于 READ）计 priority；
 * - 判据 ③：reversed 只影响输出顺序，不影响 index 语义；
 * - 判据 ④：同 index 重复 MarkRead 幂等，不重复计；
 * - 判据 ⑤：空列表进 Empty；DataMissing 且已有数据进 Failed 并保留；
 * - 判据 ⑥：Ready / Degraded(有 rejected) / Empty / Failed。
 */
class ChapterListPaneHost {

    /** 当前面板快照（不可变，外部只读）。 */
    val state: PaneState
        get() = PaneState(rows = viewRows(), current = current, reversed = reversed)

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PaneStage = PaneStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PaneMark = PaneMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapterListPaneStats = ChapterListPaneStats.Empty
        private set

    /** 源顺序目录行。 */
    private var rows: List<ChapterRow> = emptyList()

    /** 当前选中索引；-1 表示未选中。 */
    private var current: Int = -1

    /** 是否倒序展示。 */
    private var reversed: Boolean = false

    /** 是否已有过目录数据。 */
    private var hasData: Boolean = false

    /** 是否曾出现越界驳回；一旦出现持续保持 Degraded。 */
    private var hasRejected: Boolean = false

    /** 数据缺失失败位；复位或新数据就绪时清除。 */
    private var failed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，视觉侧不就地改状态，越界驳回与优先让位口径只此一处。 */
    fun dispatch(event: PaneEvent): PaneState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PaneEvent.DataReady -> onDataReady(event.rows)
            is PaneEvent.DataMissing -> onDataMissing(event.reason)
            is PaneEvent.Jump -> onJump(event.index)
            is PaneEvent.SetReversed -> onSetReversed(event.on)
            is PaneEvent.MarkRead -> onMarkRead(event.index)
            PaneEvent.Reset -> onReset()
        }
    }

    /** 判据 ③：展示顺序按 reversed 翻转，index 仍取源顺序。 */
    fun displayRows(): List<ChapterRow> {
        return if (reversed) viewRows().asReversed() else viewRows()
    }

    /** 判据 ②：输出视图里 current 行恒覆盖为 CURRENT，优先于 READ。 */
    private fun viewRows(): List<ChapterRow> {
        return rows.map { row ->
            if (row.index == current) row.copy(mark = ChapterMark.CURRENT) else row
        }
    }

    private fun onDataReady(rows: List<ChapterRow>): PaneState {
        this.rows = rows
        hasData = rows.isNotEmpty()
        failed = false
        if (current < 0 || current >= rows.size) {
            current = -1
        }
        lastMark = PaneMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onDataMissing(reason: String): PaneState {
        // 判据 ⑤：DataMissing 进入 Failed，既有行保留；reason 仅留痕不外露。
        failed = true
        lastMark = PaneMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onJump(index: Int): PaneState {
        // 判据 ①：越界驳回，索引不动。
        if (index < 0 || index >= rows.size) {
            hasRejected = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = PaneMark.REJECTED
            recomputeStage()
            return state
        }
        current = index
        lastMark = PaneMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onSetReversed(on: Boolean): PaneState {
        reversed = on
        lastMark = PaneMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onMarkRead(index: Int): PaneState {
        if (index < 0 || index >= rows.size) {
            hasRejected = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = PaneMark.REJECTED
            recomputeStage()
            return state
        }
        val row = rows[index]
        if (row.mark == ChapterMark.READ) {
            // 判据 ④：重复标记已读，幂等不重复计。
            stats = stats.copy(repeatedCount = stats.repeatedCount + 1)
            lastMark = PaneMark.IDENTICAL
            recomputeStage()
            return state
        }
        val updated = row.copy(mark = ChapterMark.READ)
        rows = rows.map { if (it.index == index) updated else it }
        if (index == current) {
            // 判据 ②：current 行输出恒为 CURRENT，READ 让位于 CURRENT。
            stats = stats.copy(priorityCount = stats.priorityCount + 1)
            lastMark = PaneMark.PRIORITY
        } else {
            lastMark = PaneMark.PLAIN
        }
        recomputeStage()
        return state
    }

    private fun onReset(): PaneState {
        rows = emptyList()
        current = -1
        reversed = false
        hasData = false
        failed = false
        lastMark = PaneMark.PLAIN
        recomputeStage()
        return state
    }

    /** 判据 ⑥：Failed 优先，其次 Empty，再 Degraded，其余 Ready。 */
    private fun recomputeStage() {
        stage = when {
            failed -> PaneStage.Failed
            !hasData -> PaneStage.Empty
            hasRejected -> PaneStage.Degraded
            else -> PaneStage.Ready
        }
    }
}
