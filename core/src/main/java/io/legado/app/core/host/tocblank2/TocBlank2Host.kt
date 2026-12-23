package io.legado.app.core.host.tocblank2

import io.legado.app.core.host.tocblank2.Blank2Event
import io.legado.app.core.host.tocblank2.Blank2Mark
import io.legado.app.core.host.tocblank2.Blank2Presentation
import io.legado.app.core.host.tocblank2.Blank2Stage
import io.legado.app.core.host.tocblank2.Blank2State
import io.legado.app.core.host.tocblank2.Blank2Row
import io.legado.app.core.host.tocblank2.TocBlank2Stats

/**
 * 目录空态判定迁移器（纯 JVM，可单测）。
 *
 * 判定优先级：Failed（装载失败）> Empty（零行）> Illegal（层级非法）>
 * AllCollapsed（全折叠）> Ready（常规）。
 *
 * 非法口径：层级越界（小于 1 或大于 4）、父级引用指向不存在的行、parentId 成环。
 * 全折叠口径：存在非根行，但可见行只剩根级，且折叠集合非空。
 */
class TocBlank2Host {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: Blank2State = Blank2State(emptyList(), emptySet(), P_READY)
        private set

    /** 宿主显式状态。 */
    var stage: Blank2Stage = Blank2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Blank2Mark = Blank2Mark.PLAIN
        private set

    /** 最近一次事件携带的入参时间戳；宿主不读系统时钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocBlank2Stats = TocBlank2Stats.Empty
        private set

    private var rows: List<Blank2Row> = emptyList()
    private var collapsed: Set<String> = emptySet()

    /** 事件入口。 */
    fun dispatch(event: Blank2Event): Blank2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is Blank2Event.DataReady -> onDataReady(event.rows, event.collapsed, event.nowMs)
            is Blank2Event.DataMissing -> onDataMissing(event.reason, event.nowMs)
            Blank2Event.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(
        raw: List<Blank2Row>,
        collapsed: Set<String>,
        nowMs: Long,
    ) {
        lastEventMs = nowMs
        rows = raw
        this.collapsed = collapsed
        when {
            rows.isEmpty() -> {
                stage = Blank2Stage.Empty
                lastMark = Blank2Mark.PLAIN
                reason = ""
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                publish(P_EMPTY)
            }
            hasIllegal(rows) -> {
                stage = Blank2Stage.Degraded
                lastMark = Blank2Mark.DEGRADED
                reason = ""
                stats = stats.copy(
                    illegalCount = stats.illegalCount + 1,
                    degradedCount = stats.degradedCount + 1,
                )
                publish(P_ILLEGAL)
            }
            isAllCollapsed(rows, collapsed) -> {
                stage = Blank2Stage.Ready
                lastMark = Blank2Mark.PLAIN
                reason = ""
                stats = stats.copy(collapsedCount = stats.collapsedCount + 1)
                publish(P_COLLAPSED)
            }
            else -> {
                stage = Blank2Stage.Ready
                lastMark = Blank2Mark.PLAIN
                reason = ""
                publish(P_READY)
            }
        }
    }

    private fun onDataMissing(reason: String, nowMs: Long) {
        lastEventMs = nowMs
        rows = emptyList()
        collapsed = emptySet()
        stage = Blank2Stage.Failed
        this.reason = reason
        lastMark = Blank2Mark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
        publish(P_FAILED)
    }

    private fun onReset() {
        rows = emptyList()
        collapsed = emptySet()
        stage = Blank2Stage.Empty
        reason = ""
        lastMark = Blank2Mark.PLAIN
        publish(P_EMPTY)
    }

    /** 层级非法：越界级数、父级引用断裂或 parentId 成环。 */
    private fun hasIllegal(list: List<Blank2Row>): Boolean {
        val ids = list.map { it.id }.toSet()
        for (row in list) {
            if (row.level < 1 || row.level > 4) return true
            if (row.parentId.isNotEmpty() && row.parentId !in ids) return true
        }
        val byId = list.associateBy { it.id }
        for (start in list.map { it.id }) {
            val visited = mutableSetOf<String>(start)
            var cur = byId[start]?.parentId ?: ""
            while (cur.isNotEmpty()) {
                if (cur in visited) return true
                visited.add(cur)
                cur = byId[cur]?.parentId ?: ""
            }
        }
        return false
    }

    /** 全折叠：存在非根行，但可见行只剩根级且折叠集合非空。 */
    private fun isAllCollapsed(list: List<Blank2Row>, collapsed: Set<String>): Boolean {
        val rootCount = list.count { it.parentId.isEmpty() }
        if (list.size == rootCount) return false
        if (collapsed.isEmpty()) return false
        val visible = visibleIds(list, collapsed)
        return visible.size == rootCount
    }

    private fun visibleIds(list: List<Blank2Row>, collapsed: Set<String>): List<String> {
        val byId = list.associateBy { it.id }
        fun hidden(id: String): Boolean {
            var cur = byId[id]?.parentId ?: return false
            while (cur.isNotEmpty()) {
                if (cur in collapsed) return true
                cur = byId[cur]?.parentId ?: return false
            }
            return false
        }
        return list.filter { !hidden(it.id) }.map { it.id }
    }

    private fun publish(presentation: Blank2Presentation) {
        state = Blank2State(rows = rows, collapsed = collapsed, presentation = presentation)
    }

    private companion object {
        val P_READY = Blank2Presentation("", "")
        val P_EMPTY = Blank2Presentation("toc.blank.empty", "toc.blank.empty.hint")
        val P_COLLAPSED = Blank2Presentation("toc.blank.collapsed", "toc.blank.collapsed.hint")
        val P_ILLEGAL = Blank2Presentation("toc.blank.illegal", "toc.blank.illegal.hint")
        val P_FAILED = Blank2Presentation("toc.blank.failed", "toc.blank.failed.hint")
    }
}
