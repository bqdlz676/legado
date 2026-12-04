package io.legado.app.core.text.layout.graph

/**
 * 关系图布局统计快照：节点 / 边 / 分圈层数、三类异常留痕计数、本帧位移与保留边数。
 *
 * @property nodeCount 节点总数（含被钳制权重的节点，不丢弃）。
 * @property edgeCount 输入边总数（剪枝前口径）。
 * @property coreCount 核心圈节点数。
 * @property nearCount 近邻圈节点数。
 * @property outerCount 外围圈节点数。
 * @property clampedCount 钳制留痕次数：权重越界 + 半径 / 间距被钳，各路汇入。
 * @property invalidCount 非法配置留痕次数：阈值逆序、半径表不足、力参数 ≤0 跳过，各路汇入。
 * @property piledCount 避让轮尽仍重叠的留痕次数（0 或 1）；据实上报，不记成已散开。
 * @property frameDisplacement 最近一帧位移总量（px），收敛判定的输入量。
 * @property retainedEdgeCount 剪枝后保留上线的边数。
 */
data class GraphStats(
    val nodeCount: Int,
    val edgeCount: Int,
    val coreCount: Int,
    val nearCount: Int,
    val outerCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val piledCount: Int,
    val frameDisplacement: Double,
    val retainedEdgeCount: Int,
) {

    companion object {
        /**
         * 统计汇总：与各阶段结果同源，不在统计层另立圈层或强度口径。
         */

        /**
         * @param nodes 布局后节点。
         * @param edges 剪枝前全量边。
         * @param retainedEdges 剪枝后保留边。
         * @param frameDisplacement 最近一帧位移总量；未跑力导向传 0。
         * @param extraClamped 权重以外的钳制留痕（半径 / 间距）次数。
         * @param invalidCount 各阶段非法配置留痕次数，由调用方按阶段结果汇入。
         * @param piled 避让是否轮尽仍重叠。
         */
        fun summarize(
            nodes: List<GraphNode>,
            edges: List<ForceEdge>,
            retainedEdges: List<ForceEdge>,
            frameDisplacement: Double = 0.0,
            extraClamped: Int = 0,
            invalidCount: Int = 0,
            piled: Boolean = false,
        ): GraphStats {
            val core = nodes.count { it.ring == GraphRing.CORE }
            val near = nodes.count { it.ring == GraphRing.NEAR }
            val outer = nodes.count { it.ring == GraphRing.OUTER }
            return GraphStats(
                nodeCount = nodes.size,
                edgeCount = edges.size,
                coreCount = core,
                nearCount = near,
                outerCount = outer,
                clampedCount = nodes.count { it.clamped } + extraClamped,
                invalidCount = invalidCount,
                piledCount = if (piled) 1 else 0,
                frameDisplacement = frameDisplacement,
                retainedEdgeCount = retainedEdges.size,
            )
        }
    }
}

