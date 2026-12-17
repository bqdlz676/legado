package io.legado.app.core.a2.search2

/**
 * 检索打分域只读统计快照。
 *
 * 为什么做成不可变快照：统计件被排行层与埋点层随时读取，字段全只读，避免上层顺手改计数
 * 造成显示值与检索记录脱节；空查询归 [EMPTY]，各计数归零、均值为 0。
 *
 * @param queryCount 上报查询次数
 * @param hitDocCount 累计命中文档条数
 * @param emptyResultCount 无命中空结果次数
 * @param invalidCount 非法兜底（invalid）次数
 * @param totalScore 命中文档得分累加
 * @param avgScore 命中文档平均得分（按命中条数摊，零命中为 0）
 */
data class Search2Stats(
    val queryCount: Int,
    val hitDocCount: Int,
    val emptyResultCount: Int,
    val invalidCount: Int,
    val totalScore: Double,
    val avgScore: Double,
) {

    companion object {
        /** 空查询基线：全部归零，供空态与兜底直接复用。 */
        val EMPTY = Search2Stats(
            queryCount = 0,
            hitDocCount = 0,
            emptyResultCount = 0,
            invalidCount = 0,
            totalScore = 0.0,
            avgScore = 0.0,
        )
    }

    /** 是否有任何上报查询；空态上层可直接走兜底展示。 */
    val nonEmpty: Boolean
        get() = queryCount > 0

    /** 无命中率：空结果次数占查询次数；零查询为 0，不除零。 */
    fun emptyRatio(): Double =
        if (queryCount == 0) 0.0 else emptyResultCount.toDouble() / queryCount
}

/**
 * 检索统计累加器：逐次上报查询结果，冻结一帧只读快照。
 *
 * 为什么均值按命中条数摊而不是按查询次数摊：未命中查询没有得分可入均值，按查询摊会把
 * 空查询的 0 混进得分口径；这里得分和只累加命中文档，均值除以命中条数。
 */
class Search2StatsRecorder {

    private var queryCount = 0
    private var hitDocCount = 0
    private var emptyResultCount = 0
    private var invalidCount = 0
    private var totalScore = 0.0

    /**
     * 上报一次查询结果：累计查询、命中、空结果与非法计数及得分和。
     */
    fun record(result: SearchResult) {
        queryCount++
        hitDocCount += result.hitCount
        // 非法兜底空集归 Invalid 桶，不重复计入空结果桶；与 Campaign2/Sandbox2 三态分桶同口径。
        if (result.hitCount == 0 && result.verdict != Search2Verdict.Invalid) {
            emptyResultCount++
        }
        if (result.verdict == Search2Verdict.Invalid) {
            invalidCount++
        }
        totalScore += result.hits.sumOf { it.score }
    }

    /** 取当前计数只读快照；平均得分按命中条数摊，零命中返 0，不除零。 */
    fun snapshot(): Search2Stats {
        val avg = if (hitDocCount == 0) 0.0 else totalScore / hitDocCount
        return Search2Stats(
            queryCount = queryCount,
            hitDocCount = hitDocCount,
            emptyResultCount = emptyResultCount,
            invalidCount = invalidCount,
            totalScore = totalScore,
            avgScore = avg,
        )
    }
}
