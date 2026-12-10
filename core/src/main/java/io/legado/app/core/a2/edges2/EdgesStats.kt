package io.legado.app.core.a2.edges2

/**
 * 描边与覆盖率支路的只读统计快照。
 *
 * @param strokeCount 描边上报次数
 * @param outsideCount 有外溢分量的描边次数
 * @param clampedCount 覆盖率越界被钳制的次数
 * @param invalidCount 描边非法与覆盖率非法合计次数
 * @param averageWidth 平均生效线宽；无描边时为 0，不除零
 * @param averageCoverage 平均覆盖率；无覆盖率样本时为 0，不除零
 */
data class EdgesStats(
    val strokeCount: Long,
    val outsideCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val averageWidth: Double,
    val averageCoverage: Double,
) {
    companion object {
        /** 空基线：计数归零、均值为 0，避免下游对 null 快照拆字段。 */
        val Empty: EdgesStats = EdgesStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：描边支路与覆盖率支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么线宽与覆盖率分开留分母：两条支路样本数天然不等，共用一个计数会让
 * 其中一类均值被另一类稀释；快照时刻各自除各自的分母。
 */
class EdgesStatsRecorder {

    private var strokeCount = 0L
    private var outsideCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var widthSum = 0.0
    private var coverageSum = 0.0
    private var coverageCount = 0L

    /** 上报一次描边：分流 outside/invalid，并累加生效线宽。 */
    fun recordStroke(result: StrokeResult) {
        strokeCount++
        if (result.outside) outsideCount++
        if (result.invalid) invalidCount++
        widthSum += result.width
    }

    /** 上报一次覆盖率：分流 clamped/invalid，并累加覆盖率。 */
    fun recordCoverage(result: CoverageResult) {
        if (result.clamped) clampedCount++
        if (result.invalid) invalidCount++
        coverageSum += result.coverage
        coverageCount++
    }

    /** 取当前计数只读快照；空基线均值归零，不做除零。 */
    fun snapshot(): EdgesStats = EdgesStats(
        strokeCount = strokeCount,
        outsideCount = outsideCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        averageWidth = if (strokeCount == 0L) 0.0 else widthSum / strokeCount,
        averageCoverage = if (coverageCount == 0L) 0.0 else coverageSum / coverageCount,
    )
}
