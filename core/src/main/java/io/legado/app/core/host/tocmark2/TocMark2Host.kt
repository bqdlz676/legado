package io.legado.app.core.host.tocmark2

import io.legado.app.core.host.tocmark2.Mark2Event
import io.legado.app.core.host.tocmark2.Mark2Mark
import io.legado.app.core.host.tocmark2.Mark2Stage
import io.legado.app.core.host.tocmark2.Mark2State
import io.legado.app.core.host.tocmark2.Mark2Row
import io.legado.app.core.host.tocmark2.TocMark2Stats

/**
 * 当前章节定位标记迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 父级引用指向不存在的行时，该行拔为根级，计 invalidCount，上溯带访问集防成环；
 * - 父链路径按根级到焦点父级排序；链上任一祖先折叠即 needExpand = true；
 * - 展开父级后的可见偏移：先把焦点父链视为已展开，再统计焦点之前、未被链外折叠祖先
 *   遮蔽的行数；无有效焦点时 offset = -1；
 * - 四态：Ready / Degraded（父链断裂）/ Empty（零行）/ Failed。
 */
class TocMark2Host {

    /** 当前定位快照（不可变，外部只读）。 */
    var state: Mark2State = Mark2State(emptyList(), -1, emptyList(), false, -1, emptySet())
        private set

    /** 宿主显式状态。 */
    var stage: Mark2Stage = Mark2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Mark2Mark = Mark2Mark.PLAIN
        private set

    /** 最近一次事件携带的入参时间戳；宿主不读系统时钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocMark2Stats = TocMark2Stats.Empty
        private set

    private var rows: List<Mark2Row> = emptyList()
    private var collapsed: Set<String> = emptySet()
    private var focusIndex: Int = -1

    /** 事件入口。 */
    fun dispatch(event: Mark2Event): Mark2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is Mark2Event.DataReady -> onDataReady(event.rows, event.nowMs)
            is Mark2Event.FocusAt -> onFocusAt(event.index, event.nowMs)
            is Mark2Event.ToggleExpand -> onToggleExpand(event.id, event.nowMs)
            is Mark2Event.DataMissing -> onDataMissing(event.reason, event.nowMs)
            Mark2Event.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(raw: List<Mark2Row>, nowMs: Long) {
        lastEventMs = nowMs
        val norm = normalize(raw)
        rows = norm.rows
        collapsed = emptySet()
        focusIndex = -1
        val degraded = norm.invalid > 0
        stats = stats.copy(
            invalidCount = stats.invalidCount + norm.invalid,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            rows.isEmpty() -> {
                stage = Mark2Stage.Empty
                lastMark = Mark2Mark.PLAIN
                reason = ""
            }
            degraded -> {
                stage = Mark2Stage.Degraded
                lastMark = Mark2Mark.DEGRADED
                reason = ""
            }
            else -> {
                stage = Mark2Stage.Ready
                lastMark = Mark2Mark.PLAIN
                reason = ""
            }
        }
        publish()
    }

    private fun onFocusAt(index: Int, nowMs: Long) {
        lastEventMs = nowMs
        if (index < 0 || index >= rows.size) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = Mark2Mark.INVALID
            reason = ""
            publish()
            return
        }
        focusIndex = index
        lastMark = Mark2Mark.PLAIN
        reason = ""
        publish()
    }

    private fun onToggleExpand(id: String, nowMs: Long) {
        lastEventMs = nowMs
        if (rows.none { it.id == id }) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = Mark2Mark.INVALID
            reason = ""
            publish()
            return
        }
        if (id in collapsed) {
            collapsed = collapsed - id
            stats = stats.copy(expandedCount = stats.expandedCount + 1)
        } else {
            collapsed = collapsed + id
        }
        lastMark = Mark2Mark.PLAIN
        reason = ""
        publish()
    }

    private fun onDataMissing(reason: String, nowMs: Long) {
        lastEventMs = nowMs
        rows = emptyList()
        collapsed = emptySet()
        focusIndex = -1
        stage = Mark2Stage.Failed
        this.reason = reason
        lastMark = Mark2Mark.INVALID
        publish()
    }

    private fun onReset() {
        rows = emptyList()
        collapsed = emptySet()
        focusIndex = -1
        stage = Mark2Stage.Empty
        reason = ""
        lastMark = Mark2Mark.PLAIN
        publish()
    }

    /** 父级引用断裂拔根；返回归一化行与断裂计数。 */
    private fun normalize(raw: List<Mark2Row>): Normalized {
        val ids = raw.map { it.id }.toSet()
        var invalid = 0
        val normalized = raw.map { row ->
            if (row.parentId.isNotEmpty() && row.parentId !in ids) {
                invalid += 1
                row.copy(parentId = "")
            } else {
                row
            }
        }
        return Normalized(normalized, invalid)
    }

    /** 计算父链（根级 → 焦点父级）。 */
    private fun buildChain(byId: Map<String, Mark2Row>): List<String> {
        if (focusIndex < 0 || focusIndex >= rows.size) return emptyList()
        val focus = rows[focusIndex]
        val up = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var cur = focus.parentId
        while (cur.isNotEmpty() && cur in byId && cur !in visited) {
            visited.add(cur)
            up.add(cur)
            val parent = byId[cur] ?: break
            cur = parent.parentId
        }
        return up.reversed()
    }

    /** 展开焦点父链后的可见偏移：焦点之前未被链外折叠祖先遮蔽的行数。 */
    private fun computeOffset(chain: List<String>): Int {
        if (focusIndex < 0 || focusIndex >= rows.size) return -1
        val byId = rows.associateBy { it.id }
        val chainSet = chain.toSet()
        fun hiddenOutsideChain(id: String): Boolean {
            var cur = byId[id]?.parentId ?: return false
            while (cur.isNotEmpty()) {
                if (cur in collapsed && cur !in chainSet) return true
                cur = byId[cur]?.parentId ?: return false
            }
            return false
        }
        var offset = 0
        for (i in rows.indices) {
            if (i == focusIndex) return offset
            if (!hiddenOutsideChain(rows[i].id)) offset += 1
        }
        return offset
    }

    private fun publish() {
        val byId = rows.associateBy { it.id }
        val chain = buildChain(byId)
        val needExpand = chain.any { it in collapsed }
        val offset = computeOffset(chain)
        state = Mark2State(
            rows = rows,
            focusIndex = focusIndex,
            chain = chain,
            needExpand = needExpand,
            offset = offset,
            collapsed = collapsed,
        )
    }

    private data class Normalized(
        val rows: List<Mark2Row>,
        val invalid: Int,
    )
}
