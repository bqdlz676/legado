package io.legado.app.core.host.inkdag

/**
 * 笔画接续成链状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 衔接判据：两条笔画任意端点对之间的平方距离不超过阈值即连通；
 * - 连通分量各自成链，链内从度 1 的端笔起沿邻接走向，成环时按已访问集合收口；
 * - 单笔画分量列入孤立集；链间与孤立集均按 id 升序；
 * - 负阈值记 INVALID 不改既有状态；空点列笔画剔除并计 rejected；
 * - 四态：Ready / Degraded（有拒笔）/ Empty / Failed。
 */
class InkdagHost {

    /** 当前链结构快照（不可变，外部只读）。 */
    var state: DagState = DagState(emptyList(), emptyList(), 0L)
        private set

    /** 宿主显式状态。 */
    var stage: DagStage = DagStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DagMark = DagMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkdagStats = InkdagStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: DagEvent): DagState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is DagEvent.GraphReady -> onGraphReady(event.strokes, event.thresholdSq)
            is DagEvent.DataMissing -> onDataMissing(event.reason)
            DagEvent.Reset -> onReset()
        }
        return state
    }

    private fun onGraphReady(strokes: List<DagStroke>, thresholdSq: Long) {
        if (thresholdSq < 0L) {
            markInvalid()
            return
        }
        val seen = mutableSetOf<String>()
        val valid = ArrayList<DagStroke>()
        var rejected = 0
        for (stroke in strokes) {
            if (!seen.add(stroke.id)) continue
            if (stroke.points.isEmpty()) {
                rejected += 1
                continue
            }
            valid.add(stroke)
        }
        stats = stats.copy(rejectedCount = stats.rejectedCount + rejected)

        val adj = buildAdjacency(valid, thresholdSq)
        val chains = ArrayList<List<String>>()
        val isolated = ArrayList<String>()
        val visited = mutableSetOf<Int>()
        for (i in valid.indices) {
            if (i in visited) continue
            val component = collectComponent(i, adj, visited)
            val ordered = orderComponent(component, valid, adj)
            if (ordered.size == 1) isolated.add(ordered.first()) else chains.add(ordered)
        }
        chains.sortBy { it.first() }
        isolated.sort()

        val merged = chains.sumOf { it.size } - chains.size
        stats = stats.copy(
            chainCount = chains.size,
            isolatedCount = isolated.size,
            mergedCount = merged,
        )
        state = DagState(chains, isolated, thresholdSq)
        reason = ""
        lastMark = DagMark.PLAIN
        stage = when {
            valid.isEmpty() -> DagStage.Empty
            rejected > 0 -> DagStage.Degraded
            else -> DagStage.Ready
        }
    }

    private fun onDataMissing(reason: String) {
        stage = DagStage.Failed
        this.reason = reason
        lastMark = DagMark.INVALID
        state = DagState(emptyList(), emptyList(), 0L)
    }

    private fun onReset() {
        stage = DagStage.Empty
        reason = ""
        lastMark = DagMark.PLAIN
        state = DagState(emptyList(), emptyList(), 0L)
    }

    private fun markInvalid() {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = DagMark.INVALID
    }

    private fun buildAdjacency(
        strokes: List<DagStroke>,
        thresholdSq: Long,
    ): Map<Int, List<Int>> {
        val adj = strokes.indices.associateWith { mutableListOf<Int>() }
        for (i in strokes.indices) {
            for (j in i + 1 until strokes.size) {
                if (connects(strokes[i], strokes[j], thresholdSq)) {
                    adj.getValue(i).add(j)
                    adj.getValue(j).add(i)
                }
            }
        }
        return adj
    }

    /** 两条笔画任意端点对在阈值内即连通。 */
    private fun connects(a: DagStroke, b: DagStroke, thresholdSq: Long): Boolean {
        val a0 = a.points.first()
        val a1 = a.points.last()
        val b0 = b.points.first()
        val b1 = b.points.last()
        return dist2(a0, b0) <= thresholdSq ||
            dist2(a0, b1) <= thresholdSq ||
            dist2(a1, b0) <= thresholdSq ||
            dist2(a1, b1) <= thresholdSq
    }

    private fun collectComponent(
        start: Int,
        adj: Map<Int, List<Int>>,
        visited: MutableSet<Int>,
    ): List<Int> {
        val comp = ArrayList<Int>()
        val queue = ArrayDeque<Int>()
        queue.addLast(start)
        visited.add(start)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            comp.add(cur)
            for (next in adj.getValue(cur)) {
                if (visited.add(next)) queue.addLast(next)
            }
        }
        return comp
    }

    /** 链内排序：优先度 1 的端笔起手；成环或分支时按已访问集合收口。 */
    private fun orderComponent(
        component: List<Int>,
        strokes: List<DagStroke>,
        adj: Map<Int, List<Int>>,
    ): List<String> {
        if (component.size == 1) return listOf(strokes[component.first()].id)
        val start = component.firstOrNull { adj.getValue(it).size == 1 }
            ?: component.minBy { strokes[it].id }
        val path = ArrayList<Int>()
        val seen = mutableSetOf<Int>()
        var cur = start
        var prev = -1
        while (cur !in seen) {
            path.add(cur)
            seen.add(cur)
            val next = adj.getValue(cur).firstOrNull { it != prev }
            if (next == null) break
            prev = cur
            cur = next
        }
        return path.map { strokes[it].id }
    }

    private fun dist2(a: InkPoint, b: InkPoint): Long {
        val dx = (a.x - b.x).toLong()
        val dy = (a.y - b.y).toLong()
        return dx * dx + dy * dy
    }

    companion object {
        /** 空笔画原因码。 */
        const val REASON_EMPTY: String = "EMPTY_STROKE"
    }
}
