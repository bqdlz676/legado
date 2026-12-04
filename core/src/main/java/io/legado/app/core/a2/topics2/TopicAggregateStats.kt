package io.legado.app.core.a2.topics2

/**
 * 专题聚合统计只读快照：条目数、桶数、合并数、未归属数与平均归属分；冻结一帧对账。
 *
 * 为什么用不可变快照：归属、合并、冷启动三支路陆续累加，直接暴露可变字段会让
 * 上层读到半更新状态；快照冻结同一批回执，平均分与各计数口径一致。
 *
 * @param itemCount 参与归属的条目总数
 * @param bucketCount 排定的专题桶数（合并前）
 * @param mergedCount 被并入同名桶的原桶个数
 * @param unassignedCount 未落任何专题的条目数
 * @param averageScore 已归属条目的平均匹配分；无归属条目为 0，不除零
 */
data class TopicAggregateStats(
    val itemCount: Long,
    val bucketCount: Long,
    val mergedCount: Long,
    val unassignedCount: Long,
    val averageScore: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val EMPTY: TopicAggregateStats = TopicAggregateStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：归属回执、桶回执、合并回执与未归属回执就地递增，[snapshot] 冻结一帧。
 *
 * 为什么分记录入口：归属条目带分数进均值，桶数、合并数与未归属只计数；合在一个
 * 入口会强迫上游先完成合并再上报归属账，聚合热页拿不到实时未归属计数。
 */
class TopicAggregateStatsRecorder {

    private var itemCount = 0L
    private var bucketCount = 0L
    private var mergedCount = 0L
    private var unassignedCount = 0L
    private var scoreSum = 0.0
    private var scoreSamples = 0L

    /** 上报一条已归属条目：按匹配分计入均值样本。 */
    fun recordAssigned(score: Double) {
        itemCount++
        val safe = if (score.isNaN() || score < 0.0) 0.0 else if (score > 1.0) 1.0 else score
        scoreSum += safe
        scoreSamples++
    }

    /** 上报一个排定专题桶：桶计数 +1。 */
    fun recordBucket() {
        bucketCount++
    }

    /** 上报一次同名合并：累加被并入的原桶个数。 */
    fun recordMerged(mergedCount: Int) {
        this.mergedCount += if (mergedCount < 0) 0 else mergedCount.toLong()
    }

    /** 上报一条未归属条目：计入总数与未归属数，不进分数均值。 */
    fun recordUnassigned() {
        itemCount++
        unassignedCount++
    }

    /** 冻结当前一帧为只读快照；均值按归属样本摊，无样本回 0.0。 */
    fun snapshot(): TopicAggregateStats {
        val average = if (scoreSamples > 0L) {
            scoreSum / scoreSamples.toDouble()
        } else {
            0.0
        }
        return TopicAggregateStats(
            itemCount = itemCount,
            bucketCount = bucketCount,
            mergedCount = mergedCount,
            unassignedCount = unassignedCount,
            averageScore = average,
        )
    }
}
