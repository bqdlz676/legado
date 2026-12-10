package io.legado.app.core.host.sluiceweight

/**
 * 排序批次台账：次数、有效/剔除数、方案切换次数、得分总量与 TopK 得分占比。
 *
 * 为什么记方案切换：两套权重结论不可直接横比，壳层回看历史时要知道口径有没有变。
 * 为什么记得分总量：TopK 得分占总量的比例，用来判断头部集中还是长尾分散。
 */
data class SluiceweightStats(
    val eventTotal: Int,
    val rankedTotal: Int,
    val invalidSegmentCount: Int,
    val schemeSwitchCount: Int,
    val lastSchemeName: String,
    val lastTopK: Int,
    val scoreSum: Double,
    val topScoreSum: Double,
) {
    companion object {
        /** 空台账哨兵。 */
        val Empty = SluiceweightStats(0, 0, 0, 0, "", 0, 0.0, 0.0)
    }

    /** 记一次排序；方案名与上次不同则记一次切换。 */
    fun recordRank(
        validCount: Int,
        invalidCount: Int,
        schemeName: String,
        k: Int,
        totalScore: Double,
        topScore: Double,
    ): SluiceweightStats {
        val switched = lastSchemeName.isNotEmpty() && lastSchemeName != schemeName
        return copy(
            eventTotal = eventTotal + 1,
            rankedTotal = rankedTotal + validCount,
            invalidSegmentCount = invalidSegmentCount + invalidCount,
            schemeSwitchCount = schemeSwitchCount + if (switched) 1 else 0,
            lastSchemeName = schemeName,
            lastTopK = k,
            scoreSum = scoreSum + totalScore,
            topScoreSum = topScoreSum + topScore,
        )
    }

    /** 记一次失败排序；仍计入事件总数，剔除数累计到台账。 */
    fun recordFailed(invalidCount: Int): SluiceweightStats = copy(
        eventTotal = eventTotal + 1,
        invalidSegmentCount = invalidSegmentCount + invalidCount,
    )

    /** TopK 得分占本次（累计）总分比例；总分非正回 0.0。 */
    val topShare: Double
        get() = if (scoreSum > 0.0) topScoreSum / scoreSum else 0.0
}
