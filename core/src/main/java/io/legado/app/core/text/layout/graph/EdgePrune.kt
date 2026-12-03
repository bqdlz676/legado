package io.legado.app.core.text.layout.graph

/**
 * 边剪枝结果快照。
 *
 * @property kept 上线保留的边，按强度降序（并列按下标序兜底，次序确定）。
 * @property dropped 被裁下的边：强度不足与超上限两类同列，调用方如需分列可按强度复核。
 * @property thinned 有边因超过上限被裁下的留痕；上层据此知道线条做过取舍，不是全量连线。
 * @property weakDropped 有边因强度低于下限被裁下的留痕。
 */
data class PrunedEdges(
    val kept: List<ForceEdge>,
    val dropped: List<ForceEdge>,
    val thinned: Boolean,
    val weakDropped: Boolean,
)

/**
 * 边筛选：先按强度下限滤弱边，再按强度降序保留上限内的强边。
 *
 * 为什么必须剪：一屏几十节点配几百条不剪的边，连线互相压糊成蜘蛛网，强关系反而看不清；
 * 剪枝只丢弱边与超量尾部，保留边的强度次序不动，线宽分层由上层按 strength 另做。
 */
object EdgePrune {

    /**
     * @param edges 待筛边；强度非有限者按弱边处理，整边进 [PrunedEdges.dropped]。
     * @param maxEdges 上线边数上限；≤0 时一条不上线。
     * @param minStrength 强度下限；低于此值的边进 dropped。
     */
    fun prune(
        edges: List<ForceEdge>,
        maxEdges: Int,
        minStrength: Double,
    ): PrunedEdges {
        val weak = mutableListOf<ForceEdge>()
        val candidates = mutableListOf<ForceEdge>()
        for (edge in edges) {
            val strength = edge.strength
            if (!strength.isFinite() || strength < minStrength) {
                weak += edge
            } else {
                candidates += edge
            }
        }
        val ordered = candidates.sortedWith(
            compareByDescending<ForceEdge> { it.strength }
                .thenBy { it.a }
                .thenBy { it.b },
        )

        val limit = maxEdges.coerceAtLeast(0)
        val thinned = ordered.size > limit
        val kept = ordered.take(limit)
        val overflow = ordered.drop(limit)

        return PrunedEdges(
            kept = kept,
            dropped = weak + overflow,
            thinned = thinned,
            weakDropped = weak.isNotEmpty(),
        )
    }
}
