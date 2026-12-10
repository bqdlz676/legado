package io.legado.app.core.host.bridleweight

/**
 * 双权重排序统计件。
 * 口径：scoredCount 为进入 TopK 的条数，avgTopScore 为 TopK 得分算术平均；
 * topScore / lowestScore 为榜单极值，gradeACount 为上等条数；
 * 权重随所用方案记录，便于复盘两套方案的排序差异。统计件沿用 data class 默认实现。
 */
data class WeightStats(
    val scoredCount: Int,
    val avgTopScore: Double,
    val topScore: Double,
    val lowestScore: Double,
    val gradeACount: Int,
    val schemeLabel: String,
    val rangeWeight: Double,
    val relayWeight: Double
) {

    /** 快照：留存当前统计副本，避免被后续排序改动。 */
    fun snapshot(): WeightStats = copy()

    companion object {
        /** 空统计：条数与得分归零，权重记均衡方案初值。 */
        val Empty = WeightStats(
            scoredCount = 0,
            avgTopScore = 0.0,
            topScore = 0.0,
            lowestScore = 0.0,
            gradeACount = 0,
            schemeLabel = WeightScheme.BALANCED.label,
            rangeWeight = WeightScheme.BALANCED.rangeWeight,
            relayWeight = WeightScheme.BALANCED.relayWeight
        )

        /**
         * 从一次排序状态汇总。
         * 为什么聚合放统计件：TopK 平均与极值口径集中维护；
         * 得分列表为空时平均与极值归零，避免除零与空表取极值异常。
         * 上等阈值与 Host.gradeOf 口径一致：总分不低于七成五。
         */
        fun fromState(state: WeightState): WeightStats {
            val scores = state.scores
            val avg = if (scores.isEmpty()) 0.0 else scores.sumOf { it.score } / scores.size
            val top = if (scores.isEmpty()) 0.0 else scores.maxOf { it.score }
            val low = if (scores.isEmpty()) 0.0 else scores.minOf { it.score }
            val gradeA = scores.count { it.score >= 0.75 }
            return WeightStats(
                scoredCount = scores.size,
                avgTopScore = avg,
                topScore = top,
                lowestScore = low,
                gradeACount = gradeA,
                schemeLabel = state.scheme.label,
                rangeWeight = state.scheme.rangeWeight,
                relayWeight = state.scheme.relayWeight
            )
        }
    }
}
