package io.legado.app.core.text.layout.topo

/**
 * 依赖拓扑自检汇总：包数 / 边数、各缺陷标记次数、环数、孤儿包数、最大入度包名。
 *
 * 口径：selfEdge / invalid / clamped 按原始边逐条计数（一条边可同时带多个标记）；
 * empty / acyclic / capped 是图级状态；edgeCount 为去重后的合法边数。
 */
data class TopoStats(
    val packageCount: Int,
    val edgeCount: Int,
    val empty: Boolean,
    val selfEdgeCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val capped: Boolean,
    val acyclic: Boolean,
    val cycleCount: Int,
    val orphanCount: Int,
    val maxInDegreePkg: String?,
) {
    companion object {
        /** 一趟串起建表 → 环检 → 接线排名，产出对账统计；不复制原始边清单。 */
        fun build(
            edges: List<ImportEdge>,
            externalCallers: Map<String, Int>? = emptyMap(),
            maxCycles: Int = CycleResult.DEFAULT_MAX_CYCLES,
        ): TopoStats {
            val graph = DepGraph.build(edges)
            val cycles = CycleResult.find(graph, maxCycles)
            val rank = WiringRank.rank(graph, externalCallers)

            val maxPkg = graph.packages()
                // maxWith 取比较器意义最大值：入度升序比较器，入度大者胜出；并列按包名字典序
                // 取最前（升序），次级键用降序配合 maxWith 落到字典序最小者。
                .maxWithOrNull(compareBy<String> { graph.inDegree(it) }.thenByDescending { it })

            return TopoStats(
                packageCount = graph.packageCount,
                edgeCount = graph.edgeCount,
                empty = graph.empty,
                selfEdgeCount = edges.count { it.selfEdge },
                invalidCount = edges.count { it.invalid },
                clampedCount = edges.count { it.clamped },
                capped = cycles.capped,
                acyclic = cycles.acyclic,
                cycleCount = cycles.cycles.size,
                orphanCount = rank.orphanCount,
                maxInDegreePkg = maxPkg,
            )
        }
    }
}
