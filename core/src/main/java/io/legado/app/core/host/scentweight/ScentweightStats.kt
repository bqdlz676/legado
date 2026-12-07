package io.legado.app.core.host.scentweight

/**
 * 双权重排序统计快照（只读累计，不参与打分判定）。
 *
 * 口径：batchCount = 触发排序的批次数；itemCount = 进入排序的条目总数；
 * invalidItemCount = 被剔出的非法条目数；balancedRuns = 均衡方案排序次数；
 * durationFirstRuns = 留香优先方案排序次数；topKCalls = 取 TopK 的次数。
 * 聚合列：scoreSum = 全部分数合计；bestScore = 出现过的最高分，供壳层看分数水位。
 */
data class ScentweightStats(
    val batchCount: Int = 0,
    val itemCount: Int = 0,
    val invalidItemCount: Int = 0,
    val balancedRuns: Int = 0,
    val durationFirstRuns: Int = 0,
    val topKCalls: Int = 0,
    val scoreSum: Double = 0.0,
    val bestScore: Double = 0.0,
) {

    /** 只读计数快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "batchCount" to batchCount,
        "itemCount" to itemCount,
        "invalidItemCount" to invalidItemCount,
        "balancedRuns" to balancedRuns,
        "durationFirstRuns" to durationFirstRuns,
        "topKCalls" to topKCalls,
    )

    /** 只读聚合快照：分数为 Double，单列一张映射，避免计数表混入小数。 */
    fun aggregate(): Map<String, Double> = mapOf(
        "scoreSum" to scoreSum,
        "bestScore" to bestScore,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScentweightStats = ScentweightStats()
    }
}
