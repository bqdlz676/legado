package io.legado.app.core.host.tocfold2

import io.legado.app.core.host.tocfold2.Fold2Event
import io.legado.app.core.host.tocfold2.Fold2Mark
import io.legado.app.core.host.tocfold2.Fold2Stage
import io.legado.app.core.host.tocfold2.Fold2State
import io.legado.app.core.host.tocfold2.Fold2VisibleRow
import io.legado.app.core.host.tocfold2.TocFold2Row
import io.legado.app.core.host.tocfold2.TocFold2Stats

/**
 * 目录层级折叠状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 层级 1 起；与父级链期望不符（跳级、负级、超四级）视为非法，归算为父链期望层级，
 *   计 invalidCount，不抛异常；超界先夹到 1..4 再比对，夹值计 clampedCount；
 * - Toggle 折叠某行只遮蔽其子树（parentId 链），兄弟行不受影响；可见序保持输入序；
 * - CollapseAll 只折叠确有子节点的行；ExpandAll 清空折叠集合；
 * - 两级独立记忆：collapsed 只存行自身折叠态，父级折叠对子树的遮蔽是派生结果；
 * - parentId 成环：起点及其链上行拔为根级，计 cycleCount，上溯带访问集不许死循环；
 * - 四态：Ready / Degraded（非法层级或成环）/ Empty（零行）/ Failed。
 */
class TocFold2Host {

    /** 当前折叠快照（不可变，外部只读）。 */
    var state: Fold2State = Fold2State(emptyList(), emptySet(), emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: Fold2Stage = Fold2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Fold2Mark = Fold2Mark.PLAIN
        private set

    /** 最近一次事件携带的入参时间戳；宿主不读系统时钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocFold2Stats = TocFold2Stats.Empty
        private set

    /** 归一化后的全量行（保持输入序）。 */
    private var rows: List<TocFold2Row> = emptyList()

    /** 各行自身的折叠态集合（第一级记忆）。 */
    private var collapsed: Set<String> = emptySet()

    /** 可见行数（派生值，对外只读）。 */
    val visibleCount: Int
        get() = state.visibleRows.size

    /** 事件入口。 */
    fun dispatch(event: Fold2Event): Fold2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is Fold2Event.DataReady -> onDataReady(event.rows, event.nowMs)
            is Fold2Event.DataMissing -> onDataMissing(event.reason, event.nowMs)
            is Fold2Event.Toggle -> onToggle(event.id, event.nowMs)
            Fold2Event.ExpandAll -> onExpandAll()
            Fold2Event.CollapseAll -> onCollapseAll()
            Fold2Event.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(raw: List<TocFold2Row>, nowMs: Long) {
        lastEventMs = nowMs
        val norm = normalize(raw)
        rows = norm.rows
        collapsed = emptySet()
        val degraded = norm.invalid > 0 || norm.cycle > 0
        stats = stats.copy(
            invalidCount = stats.invalidCount + norm.invalid,
            cycleCount = stats.cycleCount + norm.cycle,
            clampedCount = stats.clampedCount + norm.clamped,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            rows.isEmpty() -> {
                stage = Fold2Stage.Empty
                lastMark = Fold2Mark.PLAIN
                reason = ""
            }
            degraded -> {
                stage = Fold2Stage.Degraded
                lastMark = Fold2Mark.DEGRADED
                reason = ""
            }
            else -> {
                stage = Fold2Stage.Ready
                lastMark = Fold2Mark.PLAIN
                reason = ""
            }
        }
        publish()
    }

    private fun onDataMissing(reason: String, nowMs: Long) {
        lastEventMs = nowMs
        rows = emptyList()
        collapsed = emptySet()
        stage = Fold2Stage.Failed
        this.reason = reason
        lastMark = Fold2Mark.INVALID
        publish()
    }

    private fun onToggle(id: String, nowMs: Long) {
        lastEventMs = nowMs
        if (rows.none { it.id == id }) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = Fold2Mark.INVALID
            reason = ""
            return
        }
        collapsed = if (id in collapsed) collapsed - id else collapsed + id
        lastMark = Fold2Mark.PLAIN
        reason = ""
        publish()
    }

    private fun onExpandAll() {
        collapsed = emptySet()
        lastMark = Fold2Mark.PLAIN
        reason = ""
        publish()
    }

    private fun onCollapseAll() {
        val childParentIds = rows.map { it.parentId }.filter { it.isNotEmpty() }.toSet()
        collapsed = rows.filter { it.id in childParentIds }.map { it.id }.toSet()
        lastMark = Fold2Mark.PLAIN
        reason = ""
        publish()
    }

    private fun onReset() {
        rows = emptyList()
        collapsed = emptySet()
        stage = Fold2Stage.Empty
        reason = ""
        lastMark = Fold2Mark.PLAIN
        publish()
    }

    /**
     * 归一化：先打断 parentId 环（起点与链上行拔根），再按父链重算期望层级；
     * 原始层级先夹到 1..4，与期望不符即记一次非法层级。
     */
    private fun normalize(raw: List<TocFold2Row>): Normalized {
        val byId = raw.associateBy { it.id }.toMutableMap()
        var cycle = 0
        for (start in raw.map { it.id }) {
            val chain = mutableListOf<String>()
            val visited = mutableSetOf<String>(start)
            var cur = byId[start]?.parentId ?: ""
            var hit = false
            while (cur.isNotEmpty()) {
                if (cur in visited) {
                    hit = true
                    break
                }
                visited.add(cur)
                chain.add(cur)
                cur = byId[cur]?.parentId ?: ""
            }
            if (hit) {
                val toRoot = listOf(start) + chain
                cycle += toRoot.size
                for (id in toRoot) {
                    val node = byId[id] ?: continue
                    byId[id] = node.copy(parentId = "")
                }
            }
        }

        val memo = mutableMapOf<String, Int>()
        fun expected(id: String): Int {
            memo[id]?.let { return it }
            val node = byId[id] ?: run {
                memo[id] = 1
                return 1
            }
            val pid = node.parentId
            if (pid.isEmpty() || pid !in byId) {
                memo[id] = 1
                return 1
            }
            val d = expected(pid) + 1
            memo[id] = d
            return d
        }

        var invalid = 0
        var clamped = 0
        val normalized = raw.mapNotNull { original ->
            val node = byId[original.id] ?: return@mapNotNull null
            var level = original.level
            if (level < 1 || level > 4) {
                clamped += 1
                level = if (level < 1) 1 else 4
            }
            val want = expected(original.id)
            if (level != want) {
                invalid += 1
                node.copy(level = want)
            } else {
                node.copy(level = want)
            }
        }
        return Normalized(normalized, invalid, clamped, cycle)
    }

    /** 派生可见序：任一祖先在折叠集合中即不可见；被折叠行自身仍可见。 */
    private fun computeVisible(list: List<TocFold2Row>, collapsed: Set<String>): List<Fold2VisibleRow> {
        val byId = list.associateBy { it.id }
        fun hidden(id: String): Boolean {
            var cur = byId[id]?.parentId ?: return false
            while (cur.isNotEmpty()) {
                if (cur in collapsed) return true
                cur = byId[cur]?.parentId ?: return false
            }
            return false
        }
        return list.filter { !hidden(it.id) }.map {
            Fold2VisibleRow(it.id, it.title, it.level, it.level - 1)
        }
    }

    private fun publish() {
        state = Fold2State(
            rows = rows,
            collapsed = collapsed,
            visibleRows = computeVisible(rows, collapsed),
        )
    }

    private data class Normalized(
        val rows: List<TocFold2Row>,
        val invalid: Int,
        val clamped: Int,
        val cycle: Int,
    )
}
