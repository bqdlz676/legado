package io.legado.app.core.a2.recommend2

/**
 * 推荐打分域只读统计快照。
 *
 * 为什么做成不可变快照：统计件被排行层与埋点层随时读取，字段全只读，避免上层顺手改计数
 * 造成显示值与打分记录脱节；空批归 [EMPTY]，各计数归零、均值为 0。
 *
 * @param scoredCount 上报打条数
 * @param coldStartCount 冷启动回退条数
 * @param invalidCount 非法兜底（invalid）条数
 * @param bucketCounts 各分桶计数（桶名 → 条数）
 * @param avgScore 平均得分（按条数摊，零条为 0）
 * @param bestScore 最高得分（零条为 0）
 */
data class Recommend2Stats(
    val scoredCount: Int,
    val coldStartCount: Int,
    val invalidCount: Int,
    val bucketCounts: Map<String, Int>,
    val avgScore: Double,
    val bestScore: Double,
) {

    companion object {
        /** 空批基线：全部归零，桶计数为空表，供空态与兜底直接复用。 */
        val EMPTY = Recommend2Stats(
            scoredCount = 0,
            coldStartCount = 0,
            invalidCount = 0,
            bucketCounts = emptyMap(),
            avgScore = 0.0,
            bestScore = 0.0,
        )
    }

    /** 是否有任何上报条目；空批上层可直接走兜底展示。 */
    val nonEmpty: Boolean
        get() = scoredCount > 0

    /** 冷启动条数占比；零条为 0，不除零。 */
    fun coldStartShare(): Double =
        if (scoredCount == 0) 0.0 else coldStartCount.toDouble() / scoredCount

    /** 非法兜底条数占比；零条为 0，不除零。 */
    fun invalidShare(): Double =
        if (scoredCount == 0) 0.0 else invalidCount.toDouble() / scoredCount

    /** 指定桶的条数占比；桶不存在或零条为 0，不除零。 */
    fun bucketShare(bucket: String): Double {
        if (scoredCount == 0) return 0.0
        return (bucketCounts[bucket] ?: 0).toDouble() / scoredCount
    }
}

/**
 * 打分统计累加器：逐条上报打分明细，冻结一帧只读快照。
 *
 * 为什么桶计数用不可变 Map 累积：快照字段只读，累加器内部用可变 Map 计数后在 snapshot
 * 时复制成不可变表；上层拿到快照无法回写计数，避免显示值与原始打分脱节。
 */
class Recommend2StatsRecorder {

    private var scoredCount = 0
    private var coldStartCount = 0
    private var invalidCount = 0
    private val bucketCounts = mutableMapOf<String, Int>()
    private var scoreSum = 0.0
    private var bestScore = 0.0

    /**
     * 上报一条打分结果：累计条数、冷启动 / 非法计数、桶计数、得分和与最高分。
     */
    fun record(item: ScoredItem) {
        scoredCount++
        if (item.coldStart) {
            coldStartCount++
        }
        if (item.verdict == Recommend2Verdict.Invalid) {
            invalidCount++
        }
        bucketCounts[item.bucket] = (bucketCounts[item.bucket] ?: 0) + 1
        scoreSum += item.score
        if (item.score > bestScore) {
            bestScore = item.score
        }
    }

    /** 取当前计数只读快照；平均得分按条数摊，零条返 0，不除零。 */
    fun snapshot(): Recommend2Stats {
        val avg = if (scoredCount == 0) 0.0 else scoreSum / scoredCount
        return Recommend2Stats(
            scoredCount = scoredCount,
            coldStartCount = coldStartCount,
            invalidCount = invalidCount,
            bucketCounts = bucketCounts.toMap(),
            avgScore = avg,
            bestScore = bestScore,
        )
    }
}
