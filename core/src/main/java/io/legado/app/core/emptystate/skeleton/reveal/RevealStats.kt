package io.legado.app.core.emptystate.skeleton.reveal

/**
 * 骨架展示聚合统计：样本数、骨架段平均时长、全程平均时长、超时切换计数。
 *
 * 为什么空样本单独回零：平均一律除以样本数，空表若照常入会除零得 NaN，污染后续展示与判定；
 * 这里空样本直接返回 [EMPTY] 全零计数，上层判 `sampleCount == 0` 即可区分「还没采到」与
 * 「采到了全零」。聚合只读轨迹列表，不改 [RevealTrace] 原物。
 *
 * @param sampleCount 已聚合轨迹条数。
 * @param avgSkeletonMs 骨架段平均时长（毫秒），空样本为 0。
 * @param avgTotalMs 全程平均时长（毫秒），空样本为 0。
 * @param timeoutCount 触顶强制切换的条数。
 */
data class RevealStats(
    val sampleCount: Int,
    val avgSkeletonMs: Double,
    val avgTotalMs: Double,
    val timeoutCount: Int,
) {

    companion object {

        /** 空样本基准：全零，不参与任何除法。 */
        val EMPTY: RevealStats = RevealStats(0, 0.0, 0.0, 0)

        /**
         * 从轨迹列表聚合：空表直接返 [EMPTY]，不做除零；非空表算两条平均并数超时条数。
         */
        fun record(traces: List<RevealTrace>): RevealStats {
            if (traces.isEmpty()) return EMPTY

            val n = traces.size
            val avgSkeleton = traces.sumOf { it.skeletonMs }.toDouble() / n
            val avgTotal = traces.sumOf { it.totalMs }.toDouble() / n
            val timeouts = traces.count { it.timedOut }
            return RevealStats(
                sampleCount = n,
                avgSkeletonMs = avgSkeleton,
                avgTotalMs = avgTotal,
                timeoutCount = timeouts,
            )
        }
    }
}
