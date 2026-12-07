package io.legado.app.core.host.ringpitchweight

/**
 * 双权重排序累计统计：上榜数、剔除数、失败数、最近方案与平均分。
 * 不可变 data class：每次排序返回新实例。
 */
data class RingpitchweightStats(
    val rankedCount: Int,
    val excludedCount: Int,
    val invalidCount: Int,
    val schemeLabel: String,
    val lastTopK: Int,
    val avgTotalScore: Double,
    val avgPitchScore: Double,
    val avgConsistencyScore: Double
) {
    /** 快照即自身。 */
    fun snapshot(): RingpitchweightStats = this

    /** 记录一次成功排序：刷新上榜数、剔除数、方案、TopK 与上榜平均分。 */
    fun recordRanked(
        ranked: RingpitchweightState.Ranked,
        excluded: Int
    ): RingpitchweightStats {
        val avg = averageOf(ranked.entries) { it.totalScore }
        val avgPitch = averageOf(ranked.entries) { it.pitchScore }
        val avgConsistency = averageOf(ranked.entries) { it.consistencyScore }
        return copy(
            rankedCount = ranked.entries.size,
            excludedCount = excluded,
            schemeLabel = ranked.scheme.label,
            lastTopK = ranked.topK,
            avgTotalScore = avg,
            avgPitchScore = avgPitch,
            avgConsistencyScore = avgConsistency
        )
    }

    /** 记录一次失败排序：只计失败数，最近方案与平均分保留。 */
    fun recordInvalid(): RingpitchweightStats = copy(invalidCount = invalidCount + 1)

    /** 条目均值公共算法：空列表返回零，避免除零。 */
    private fun averageOf(
        entries: List<WeightedEntry>,
        selector: (WeightedEntry) -> Double
    ): Double = if (entries.isEmpty()) {
        0.0
    } else {
        entries.sumOf { selector(it) } / entries.size
    }

    companion object {
        /** 空统计。 */
        val Empty = RingpitchweightStats(
            rankedCount = 0,
            excludedCount = 0,
            invalidCount = 0,
            schemeLabel = "",
            lastTopK = 0,
            avgTotalScore = 0.0,
            avgPitchScore = 0.0,
            avgConsistencyScore = 0.0
        )
    }
}
