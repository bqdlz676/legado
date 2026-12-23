package io.legado.app.core.lexicon.variant2

/**
 * 异体层统计只读快照。
 *
 * @property pairCount 已登记异体对条数（不含 conflict 拒登）
 * @property conflictCount 一异体二正体的冲突次数
 * @property clusterCount 异体簇个数（单字自成一簇也算一簇）
 * @property maxClusterSize 最大簇成员数；空表为 0
 * @property avgClusterSize 平均每簇成员数；空表为 0.0
 */
data class VariantStats(
    val pairCount: Int,
    val conflictCount: Int,
    val clusterCount: Int,
    val maxClusterSize: Int,
    val avgClusterSize: Double,
) {
    companion object {
        /** 空基线：计数归零、均值 0.0，避免下游拆字段碰空指针。 */
        val Empty: VariantStats = VariantStats(0, 0, 0, 0, 0.0)

        /** 由对登记表与簇并查集装配快照；空输入全零，不抛。 */
        fun build(registry: VariantPair, group: VariantGroup2): VariantStats {
            val clusters = group.clusters()
            val max = clusters.maxOfOrNull { it.size } ?: 0
            val avg = if (clusters.isEmpty()) 0.0 else group.size().toDouble() / clusters.size
            return VariantStats(
                pairCount = registry.size(),
                conflictCount = registry.conflictCount,
                clusterCount = clusters.size,
                maxClusterSize = max,
                avgClusterSize = avg,
            )
        }
    }
}
