package io.legado.app.core.a2.lodb2

/**
 * 细节层级画像只读快照。
 *
 * @param selectCount 层级选择上报总次数
 * @param clampedCount 层级越界被钳制次数
 * @param renormalizedCount 权重被重新归一次数
 * @param overlapCount 两层同号落在重叠区次数
 * @param invalidCount 阈值或层级判 invalid 次数
 * @param avgLevel 平均选定层级；无记录为 0，不除零
 * @param distribution 各层级命中次数（层级 → 次数）；无记录为空表
 */
data class LodStats(
    val selectCount: Long,
    val clampedCount: Long,
    val renormalizedCount: Long,
    val overlapCount: Long,
    val invalidCount: Long,
    val avgLevel: Double,
    val distribution: Map<Int, Int>,
) {
    companion object {
        /** 空基线：计数归零、平均层级 0、分布空表。 */
        val Empty: LodStats = LodStats(0, 0, 0, 0, 0, 0.0, emptyMap())
    }
}

/**
 * 层级画像累加器：选择结果与过渡权重同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么平均层级只摊选择上报：淡入淡出的权重对不是一次独立选层，计入平均会把
 * 跨层瞬间的两层都算成命中，拉偏真实层级分布；分布表同样只记选定层。
 */
class LodStatsRecorder {

    private var selectCount = 0L
    private var clampedCount = 0L
    private var renormalizedCount = 0L
    private var overlapCount = 0L
    private var invalidCount = 0L
    private var levelSum = 0L
    private val distribution = HashMap<Int, Int>()

    /** 上报一条层级选择结果：累计标记、层级和与分布投票。 */
    fun recordChoice(choice: LevelChoice) {
        selectCount++
        levelSum += choice.level
        distribution[choice.level] = distribution.getOrDefault(choice.level, 0) + 1
        if (choice.clamped) clampedCount++
        if (choice.invalid) invalidCount++
    }

    /** 上报一条跨层权重对：累计权重归一与重叠区标记。 */
    fun recordFade(pair: FadePair) {
        if (pair.renormalized) renormalizedCount++
        if (pair.overlap) overlapCount++
    }

    /** 取当前计数只读快照；平均层级按选择次数摊，零记录返 0，分布复制出表防外改。 */
    fun snapshot(): LodStats {
        val avg = if (selectCount == 0L) 0.0 else levelSum.toDouble() / selectCount
        return LodStats(
            selectCount = selectCount,
            clampedCount = clampedCount,
            renormalizedCount = renormalizedCount,
            overlapCount = overlapCount,
            invalidCount = invalidCount,
            avgLevel = avg,
            distribution = distribution.toMap(),
        )
    }
}
