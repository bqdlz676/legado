package io.legado.app.core.host.dryingrackweight

/** 双权重排序统计快照：均分与两段贡献占比均值，空排序回落 Empty。 */
data class WeightStats(
    val sampleCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val schemeCode: Int,
    val avgScore: Double,
    val minScore: Double,
    val maxScore: Double,
    val avgCountSegment: Double,
    val avgMoistSegment: Double,
    val topSize: Int,
) {
    /** 快照出口：统计件不暴露内部可变结构，调用方拿到的是只读视图。 */
    fun snapshot(): WeightStats = this

    companion object {
        /** 空排序兜底：所有汇总值为确定零值。 */
        val Empty = WeightStats(
            sampleCount = 0,
            validCount = 0,
            invalidCount = 0,
            schemeCode = 0,
            avgScore = 0.0,
            minScore = 0.0,
            maxScore = 0.0,
            avgCountSegment = 0.0,
            avgMoistSegment = 0.0,
            topSize = 0,
        )
    }
}

/** 双权重统计宿主：纯聚合，只依赖本包状态类型，不跨包引用。 */
class DryingrackweightStats {

    /** 汇总一次排序结果；无合法批次时返回 Empty，避免除零。 */
    fun summarize(state: WeightRankState): WeightStats {
        if (state.ranked.isEmpty()) return WeightStats.Empty
        val avgScore = state.ranked.map { it.score }.average()
        val minScore = state.ranked.minOf { it.score }
        val maxScore = state.ranked.maxOf { it.score }
        val avgCount = state.ranked.map { it.countSegmentRatio }.average()
        val avgMoist = state.ranked.map { it.moistSegmentRatio }.average()
        return WeightStats(
            sampleCount = state.totalBatches,
            validCount = state.validCount,
            invalidCount = state.invalidCount,
            schemeCode = state.schemeCode,
            avgScore = avgScore,
            minScore = minScore,
            maxScore = maxScore,
            avgCountSegment = avgCount,
            avgMoistSegment = avgMoist,
            topSize = state.topItems.size,
        )
    }

    /** 取得分最高批次的 id；无合法批次时回落空串。 */
    fun topId(state: WeightRankState): String = state.ranked.firstOrNull()?.id ?: ""

    /** 取得分最低批次的 id；无合法批次回落空串，不补零分批次冒充末位。 */
    fun lastId(state: WeightRankState): String = state.ranked.lastOrNull()?.id ?: ""

    /** 合法批次占比；无批次回落 0.0，避免除零。 */
    fun validRatio(state: WeightRankState): Double {
        if (state.totalBatches == 0) return 0.0
        return state.validCount.toDouble() / state.totalBatches
    }

    /** 非法批次占比：与合法占比互补，和为 1。 */
    fun invalidRatio(state: WeightRankState): Double = 1.0 - validRatio(state)

    /** 方案中文名直取：与排序状态记录的方案标签一致，统计视图不另写方案名。 */
    fun schemeName(state: WeightRankState): String = state.schemeLabel

    /** 精选条数占合法批次比例；无合法批次回落 0.0，避免除零。 */
    fun topRatio(state: WeightRankState): Double {
        if (state.validCount == 0) return 0.0
        return state.topItems.size.toDouble() / state.validCount
    }

    /** 两段贡献均衡度：株数段与含水段占比差绝对值的均值；差值越大越偏科，供判断方案是否失衡。 */
    fun segmentGap(state: WeightRankState): Double {
        if (state.ranked.isEmpty()) return 0.0
        return state.ranked.map { kotlin.math.abs(it.countSegmentRatio - it.moistSegmentRatio) }.average()
    }
}
