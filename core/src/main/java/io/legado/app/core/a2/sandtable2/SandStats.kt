package io.legado.app.core.a2.sandtable2

/**
 * 沙盘画像只读快照。
 *
 * @param cellCount 落格单元上报总数
 * @param stackedCount 同格叠压（stacked）次数
 * @param clampedCount 坐标越界钳制（clamped）次数
 * @param invalidCount 口径非法被兜底（invalid）次数
 * @param avgHeight 平均起伏高度（各格累计高度摊到落格数）；无记录为 0，不除零
 * @param coverage 覆盖率：落格数 / 沙盘总格数；容量为 0 或无记录为 0
 */
data class SandStats(
    val cellCount: Long,
    val stackedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val avgHeight: Double,
    val coverage: Double,
) {

    companion object {
        /** 空基线：计数归零、均值与覆盖率为 0，避免下游对 null 快照拆字段。 */
        val Empty: SandStats = SandStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 沙盘累加器：沙层结果与坐标口径同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么覆盖率按构造时给定的沙盘容量摊：容量是沙盘边界属性，随单上报会被越界
 * 钳制结果带偏；固定基线后，覆盖率才反映「落了多少格」这一件事。
 */
class SandStatsRecorder(
    private val capacity: Long,
) {

    private var cellCount = 0L
    private var stackedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var heightSum = 0.0

    /**
     * 上报一格沙层：累计格数、叠压、高度与越界 / 非法标记。
     *
     * @param cell 堆积结果单元
     * @param clamped 该格坐标越界被钳制
     * @param invalid 该轮口径非法被兜底
     */
    fun record(cell: ReliefCell, clamped: Boolean, invalid: Boolean) {
        cellCount++
        if (cell.stacked) stackedCount++
        if (clamped) clampedCount++
        if (invalid) invalidCount++
        heightSum += cell.height
    }

    /** 取当前计数只读快照；均值与覆盖率按落格数 / 容量摊，零记录返 0，不除零。 */
    fun snapshot(): SandStats {
        val avg = if (cellCount == 0L) 0.0 else heightSum / cellCount
        val coverage = if (capacity <= 0L || cellCount == 0L) 0.0 else cellCount.toDouble() / capacity
        return SandStats(
            cellCount = cellCount,
            stackedCount = stackedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            avgHeight = avg,
            coverage = coverage,
        )
    }
}
