package io.legado.app.core.host.nebulaweight

/**
 * 排序统计快照。
 * topDurationShare / topPeakShare 为首名事件的分项贡献占比，二者之和为一；
 * topScoreShare 为首名总分在本批总分中的集中度；topGap 为头名断层差；
 * flipCount 为两方案名次发生翻转的事件数，用于衡量权重选择对结论的影响。
 */
data class NebulaWeightStats(
    val eventCount: Int,
    val topId: String,
    val topScore: Double,
    val topDurationShare: Double,
    val topPeakShare: Double,
    val topScoreShare: Double,
    val schemeLabel: String,
    val minScore: Double,
    val maxScore: Double,
    val topGap: Double,
    val flipCount: Int
) {
    /** 快照恒等返回：统计值在构造时定型。 */
    fun snapshot(): NebulaWeightStats = this

    companion object {
        /** 空态兜底：计数为零，榜首记空串，占比与区间全部置零。 */
        val Empty = NebulaWeightStats(
            eventCount = 0,
            topId = "",
            topScore = 0.0,
            topDurationShare = 0.0,
            topPeakShare = 0.0,
            topScoreShare = 0.0,
            schemeLabel = "",
            minScore = 0.0,
            maxScore = 0.0,
            topGap = 0.0,
            flipCount = 0
        )
    }
}

/** 统计计算器：从 Ranked 状态、成绩区间与方案对照派生快照，纯函数。 */
class NebulaWeightStatsCalculator {

    /**
     * 汇总排序结果。
     * range 与 flips 为可选补充：缺省时区间与翻转计数记零，不强制调用方先算对照。
     */
    fun summarize(
        state: NebulaWeightState,
        range: NebulaScoreRange? = null,
        flips: List<NebulaSchemeFlip> = emptyList()
    ): NebulaWeightStats {
        if (state is NebulaWeightState.Empty) {
            return NebulaWeightStats.Empty
        }
        val ranked = state as NebulaWeightState.Ranked
        if (ranked.events.isEmpty()) {
            return NebulaWeightStats.Empty
        }
        val top = ranked.events.first()
        val batchTotal = ranked.events.sumOf { it.totalScore }
        val topShare = if (batchTotal > 1.0e-12) top.totalScore / batchTotal else 0.0
        val durationShare = if (top.totalScore > 1.0e-12) top.durationScore / top.totalScore else 0.0
        val peakShare = if (top.totalScore > 1.0e-12) top.peakScore / top.totalScore else 0.0
        val flipCount = flips.count { it.rankDelta != 0 }
        return NebulaWeightStats(
            eventCount = ranked.events.size,
            topId = top.id,
            topScore = top.totalScore,
            topDurationShare = durationShare,
            topPeakShare = peakShare,
            topScoreShare = topShare,
            schemeLabel = ranked.scheme.label,
            minScore = range?.minScore ?: 0.0,
            maxScore = range?.maxScore ?: 0.0,
            topGap = range?.topGap ?: 0.0,
            flipCount = flipCount
        )
    }
}
