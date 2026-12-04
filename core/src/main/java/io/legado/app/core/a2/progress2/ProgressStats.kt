package io.legado.app.core.a2.progress2

/**
 * 定位画像只读快照：定位次数、partial/clamped/invalid 计数、平均章内偏移。
 *
 * 为什么用不可变快照：计数在翻页链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态（比如次数已加、偏移和还没加）；取快照时刻冻结一帧，
 * 命中率与对账基于同一帧数字。
 *
 * @param locateCount 定位上报总次数
 * @param partialCount 缺项定位次数
 * @param clampedCount 章索引越界被钳次数
 * @param invalidCount 含负数脏数据次数
 * @param avgChapterOffset 平均章内偏移；无记录时为 0，不除零
 */
data class ProgressStats(
    val locateCount: Long,
    val partialCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val avgChapterOffset: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: ProgressStats = ProgressStats(0, 0, 0, 0, 0.0)
    }

    /** 完整定位占比：partial 越少说明同步链路越完整；无记录时记 0。 */
    val completeRatio: Double
        get() = if (locateCount == 0L) 0.0 else 1.0 - partialCount.toDouble() / locateCount
}

/**
 * 可变累加器：定位决策点就地递增，取 [snapshot] 冻结一帧上报。
 * 本层只计数与求均值，不决定定位口径；解析结果由 [Locator.resolve] 给出。
 */
class ProgressStatsRecorder {

    private var locateCount = 0L
    private var partialCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var chapterOffsetSum = 0L

    /**
     * 上报一次定位。
     *
     * 章内偏移计入平均口径：即使该次定位是 partial 或 invalid，其兜底后的偏移
     * 仍参与平均——平均看的是落盘位置分布，而不是只统计干净记录。
     */
    fun record(resolution: Resolution) {
        locateCount++
        if (resolution.partial) partialCount++
        if (resolution.clamped) clampedCount++
        if (resolution.invalid) invalidCount++
        chapterOffsetSum += resolution.chapterOffset.toLong()
    }

    /** 取当前计数只读快照；平均章内偏移按上报次数摊，零记录返 0。 */
    fun snapshot(): ProgressStats {
        val avg = if (locateCount == 0L) 0.0 else chapterOffsetSum.toDouble() / locateCount
        return ProgressStats(
            locateCount = locateCount,
            partialCount = partialCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            avgChapterOffset = avg,
        )
    }
}
