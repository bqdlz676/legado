package io.legado.app.core.a2.recall2

/**
 * 召回链路只读统计快照。
 *
 * @param queryCount 完成的查询轮次
 * @param zeroScoreCount 三因子全零的候选条数
 * @param allFilteredCount 整轮候选被全部过滤的轮次
 * @param avgHits 平均每轮命中数 = 保留候选总数 / 查询轮次；无查询为 0，不做除零
 */
data class RecallStats(
    val queryCount: Int,
    val zeroScoreCount: Int,
    val allFilteredCount: Int,
    val avgHits: Double,
) {

    companion object {

        /** 空集归零快照：计数全 0、均值 0。
         *  为什么显式造一份：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: RecallStats = RecallStats(
            queryCount = 0,
            zeroScoreCount = 0,
            allFilteredCount = 0,
            avgHits = 0.0,
        )

        /** 由累加器装快照；查询轮次为零时均值交归零口径，堵住除零异常。 */
        fun snapshot(
            queryCount: Int,
            zeroScoreCount: Int,
            allFilteredCount: Int,
            hitTotal: Int,
        ): RecallStats {
            val avg = if (queryCount > 0) hitTotal.toDouble() / queryCount else 0.0
            return RecallStats(
                queryCount = queryCount,
                zeroScoreCount = zeroScoreCount,
                allFilteredCount = allFilteredCount,
                avgHits = avg,
            )
        }
    }
}

/**
 * 召回期统计累加器：只增不改，与只读快照分开。
 *
 * 为什么累加器独立成类：快照不能边查询边写；可变计数收进 recorder，读统计时取
 * 不可变快照，避免快照被后续查询污染。
 */
class RecallStatsRecorder {

    private var queries = 0
    private var zeroScores = 0
    private var allFiltered = 0
    private var hitTotal = 0

    /**
     * 记一轮查询。
     *
     * @param score 该轮打分结果；纯过滤轮次可传 null，不计 zeroScore
     * @param filter 该轮过滤结果；纯打分轮次可传 null，不计命中与 allFiltered
     */
    fun addQuery(score: ScoreResult?, filter: FilterResult?) {
        queries += 1
        if (score?.zeroScore == true) zeroScores += 1
        if (filter?.allFiltered == true) allFiltered += 1
        hitTotal += filter?.kept?.size ?: 0
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): RecallStats = RecallStats.snapshot(
        queryCount = queries,
        zeroScoreCount = zeroScores,
        allFilteredCount = allFiltered,
        hitTotal = hitTotal,
    )
}
