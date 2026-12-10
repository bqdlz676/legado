package io.legado.app.core.a2.layers2

/**
 * 图层画像只读快照：层数、tie/empty 计数、平均 z。
 *
 * @param layers 层次总数
 * @param ties 与其他层同 z 的层数（同组 z 内每一层都计入，供排查叠放歧义）
 * @param emptyHits 命中测试落到全透明/空清单的次数
 * @param averageZ 全部层次的平均 z；空清单记 0 不除零
 */
data class LayersStats(
    val layers: Long,
    val ties: Long,
    val emptyHits: Long,
    val averageZ: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: LayersStats = LayersStats(0, 0, 0, 0.0)
    }
}

/**
 * 图层画像装配器：次序节点与命中结果各取一口径，拼成一张对账快照。
 * 本层不重判透明与叠放，只做归拢与均值换算；同 z 歧义按组统计，不在两层各算一遍。
 */
object LayersStatsBuilder {

    /**
     * 由层次清单 [nodes] 与命中结果清单 [hits] 生成画像。
     *
     * tie 分母取同 z 组内的层数；平均 z 按全部层次摊算；空清单记 0，不除零。
     */
    fun build(nodes: List<LayerNode>, hits: List<HitResult>): LayersStats {
        val zGroups = nodes.groupBy { it.z }
        val ties = zGroups.values.filter { it.size > 1 }.sumOf { it.size }.toLong()
        val averageZ = if (nodes.isEmpty()) {
            0.0
        } else {
            nodes.map { it.z.toDouble() }.average()
        }
        val emptyHits = hits.count { it.empty }.toLong()
        return LayersStats(
            layers = nodes.size.toLong(),
            ties = ties,
            emptyHits = emptyHits,
            averageZ = averageZ,
        )
    }
}
