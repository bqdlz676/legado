package io.legado.app.core.host.tocfold

import io.legado.app.core.host.tocfold.FoldEvent
import io.legado.app.core.host.tocfold.FoldMark
import io.legado.app.core.host.tocfold.FoldStage
import io.legado.app.core.host.tocfold.FoldState
import io.legado.app.core.host.tocfold.TocFoldStats
import io.legado.app.core.host.tocfold.TocNode

/**
 * 目录层级折叠状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 深度从 0 起；与父级深度不衔接（含跳级、负深度）视为非法，节点挂到最近存在的父，
 *   深度归一化为期望深度，计 invalidCount，不抛异常；
 * - Toggle 折叠某节点只遮蔽其子树（parentId 链），兄弟节点不受影响；visibleIds 保持
 *   原始输入序；
 * - CollapseAll 只折叠确有子节点的节点；ExpandAll 清空 collapsed；
 * - 两级独立记忆：collapsed 只存节点自身折叠态，父级折叠对子树的遮蔽是派生结果，
 *   折叠父节点不改写子节点标记，展开父节点后子节点恢复各自原折叠态；
 * - parentId 成环：起点及其链上节点拔为根级，计 cycleCount，上溯带访问集不许死循环；
 * - 四态：Ready / Degraded（非法深度或成环）/ Empty（零节点）/ Failed。
 */
class TocFoldHost {

    /** 当前折叠快照（不可变，外部只读）。 */
    var state: FoldState = FoldState(emptyList(), emptySet(), emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: FoldStage = FoldStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FoldMark = FoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocFoldStats = TocFoldStats.Empty
        private set

    /** 归一化后的全量节点（保持输入序）。 */
    private var nodes: List<TocNode> = emptyList()

    /** 各节点自身的折叠态集合（第一级记忆）。 */
    private var collapsed: Set<String> = emptySet()

    /** 事件入口。 */
    fun dispatch(event: FoldEvent): FoldState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FoldEvent.DataReady -> onDataReady(event.nodes)
            is FoldEvent.DataMissing -> onDataMissing(event.reason)
            is FoldEvent.Toggle -> onToggle(event.id)
            FoldEvent.ExpandAll -> onExpandAll()
            FoldEvent.CollapseAll -> onCollapseAll()
            FoldEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<TocNode>): FoldState {
        val norm = normalize(raw)
        nodes = norm.nodes
        collapsed = emptySet()
        val degraded = norm.invalidDepth > 0 || norm.cycleNodes > 0
        stats = stats.copy(
            invalidCount = stats.invalidCount + norm.invalidDepth,
            cycleCount = stats.cycleCount + norm.cycleNodes,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            nodes.isEmpty() -> {
                stage = FoldStage.Empty
                lastMark = FoldMark.PLAIN
                reason = null
            }
            degraded -> {
                stage = FoldStage.Degraded
                lastMark = FoldMark.DEGRADED
                reason = null
            }
            else -> {
                stage = FoldStage.Ready
                lastMark = FoldMark.PLAIN
                reason = null
            }
        }
        publish()
        return state
    }

    private fun onDataMissing(reason: String): FoldState {
        nodes = emptyList()
        collapsed = emptySet()
        stage = FoldStage.Failed
        this.reason = reason
        lastMark = FoldMark.INVALID
        publish()
        return state
    }

    private fun onToggle(id: String): FoldState {
        if (nodes.none { it.id == id }) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = FoldMark.INVALID
            reason = null
            return state
        }
        collapsed = if (id in collapsed) collapsed - id else collapsed + id
        lastMark = FoldMark.PLAIN
        reason = null
        publish()
        return state
    }

    private fun onExpandAll(): FoldState {
        collapsed = emptySet()
        lastMark = FoldMark.PLAIN
        reason = null
        publish()
        return state
    }

    private fun onCollapseAll(): FoldState {
        val childParentIds = nodes.mapNotNull { it.parentId }.toSet()
        collapsed = nodes.filter { it.id in childParentIds }.map { it.id }.toSet()
        lastMark = FoldMark.PLAIN
        reason = null
        publish()
        return state
    }

    private fun onReset(): FoldState {
        nodes = emptyList()
        collapsed = emptySet()
        stage = FoldStage.Empty
        reason = null
        lastMark = FoldMark.PLAIN
        publish()
        return state
    }

    /**
     * 归一化：先打断 parentId 环（起点与链上节点拔根），再按父级链重算期望深度，
     * 原始深度与期望不符即记一次非法深度。
     */
    private fun normalize(raw: List<TocNode>): Normalized {
        val byId: MutableMap<String, TocNode> = raw.associateBy { it.id }.toMutableMap()
        var cycleNodes = 0

        for (start in raw.map { it.id }) {
            val chain = mutableListOf<String>()
            val visited = mutableSetOf<String>(start)
            var cur = byId[start]?.parentId
            var cycleHit = false
            while (cur != null) {
                if (cur in visited) {
                    cycleHit = true
                    break
                }
                visited.add(cur)
                chain.add(cur)
                cur = byId[cur]?.parentId
            }
            if (cycleHit) {
                val toRoot = listOf(start) + chain
                cycleNodes += toRoot.size
                for (id in toRoot) {
                    val node = byId[id] ?: continue
                    byId[id] = node.copy(parentId = null)
                }
            }
        }

        val depthMemo = mutableMapOf<String, Int>()
        fun expectedDepth(id: String): Int {
            depthMemo[id]?.let { return it }
            val node = byId[id] ?: return 0
            val pid = node.parentId
            if (pid == null || pid !in byId) {
                depthMemo[id] = 0
                return 0
            }
            val d = expectedDepth(pid) + 1
            depthMemo[id] = d
            return d
        }

        var invalidDepth = 0
        val normalized = raw.mapNotNull { original ->
            val node = byId[original.id] ?: return@mapNotNull null
            val expected = expectedDepth(original.id)
            if (original.depth != expected) {
                invalidDepth += 1
                node.copy(depth = expected)
            } else {
                node
            }
        }
        return Normalized(normalized, invalidDepth, cycleNodes)
    }

    /** 派生可见序：任一祖先在 collapsed 中即不可见；被折叠节点自身仍可见。 */
    private fun computeVisible(list: List<TocNode>, collapsed: Set<String>): List<String> {
        val byId = list.associateBy { it.id }
        fun hasCollapsedAncestor(id: String): Boolean {
            var cur = byId[id]?.parentId
            while (cur != null) {
                if (cur in collapsed) return true
                cur = byId[cur]?.parentId
            }
            return false
        }
        return list.filter { !hasCollapsedAncestor(it.id) }.map { it.id }
    }

    private fun publish() {
        state = FoldState(
            nodes = nodes,
            collapsed = collapsed,
            visibleIds = computeVisible(nodes, collapsed),
        )
    }

    private data class Normalized(
        val nodes: List<TocNode>,
        val invalidDepth: Int,
        val cycleNodes: Int,
    )
}
