package io.legado.app.core.a2.terrainup2

/**
 * 地形隆升画像只读快照。
 *
 * 为什么用不可变快照：计数在采样链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param sampleCount 有效上报采样次数
 * @param clampedCount 越界被边缘钳位的采样次数
 * @param renormalizedCount 权重被重归一的卷积次数
 * @param invalidCount 非法采样与非法卷积事件合计
 * @param maxHeight 已记录高度场中的最高高度；无样本为 0
 * @param minHeight 已记录高度场中的最低高度；无样本为 0
 * @param avgSlope 相邻格高度差绝对值的平均坡度；空场为 0，不除零
 */
data class TerrainStats(
    val sampleCount: Long,
    val clampedCount: Long,
    val renormalizedCount: Long,
    val invalidCount: Long,
    val maxHeight: Double,
    val minHeight: Double,
    val avgSlope: Double,
) {

    companion object {
        /** 空基线：计数归零、高度与坡度取 0，避免下游对 null 快照拆字段。 */
        val Empty: TerrainStats = TerrainStats(0, 0, 0, 0, 0.0, 0.0, 0.0)
    }
}

/**
 * 地形统计可变累加器：采样、卷积边界事件与高度场就地上报，取 [snapshot] 冻结一帧。
 * 采样判定归 [Height]，卷积口径归 [Smooth]，本层只计数、求极值与平均坡度。
 */
class TerrainStatsRecorder {

    private var sampleCount = 0L
    private var clampedCount = 0L
    private var renormalizedCount = 0L
    private var invalidCount = 0L
    private var maxHeight = 0.0
    private var minHeight = 0.0
    private var hasHeight = false
    private var slopeSum = 0.0
    private var adjacencyCount = 0L

    /** 上报一次采样；invalid 样本不计入次数，只累计非法事件。 */
    fun record(sample: HeightSample) {
        if (sample.invalid) {
            invalidCount++
            return
        }
        sampleCount++
        if (sample.clamped) clampedCount++
        foldHeight(sample.value)
    }

    /** 上报一次卷积结果：重归一与非法事件单独计数；平滑后的高度场并入极值与坡度。 */
    fun recordSmooth(result: SmoothResult) {
        if (result.renormalized) renormalizedCount++
        if (result.invalid) invalidCount++
        recordElevations(result.grid)
    }

    /** 把一帧高度场并入极值，并按水平、垂直相邻格累计坡度。 */
    fun recordElevations(grid: List<List<Double>>) {
        val rows = grid.size
        if (rows == 0) return
        for (r in 0 until rows) {
            val row = grid[r]
            for (c in row.indices) foldHeight(row[c])
        }
        for (r in 0 until rows) {
            val row = grid[r]
            for (c in row.indices) {
                if (c + 1 < row.size) {
                    adjacencyCount++
                    slopeSum += absDiff(row[c], row[c + 1])
                }
                if (r + 1 < rows && c < grid[r + 1].size) {
                    adjacencyCount++
                    slopeSum += absDiff(row[c], grid[r + 1][c])
                }
            }
        }
    }

    private fun foldHeight(value: Double) {
        if (!value.isFinite()) return
        if (!hasHeight) {
            maxHeight = value
            minHeight = value
            hasHeight = true
            return
        }
        if (value > maxHeight) maxHeight = value
        if (value < minHeight) minHeight = value
    }

    private fun absDiff(a: Double, b: Double): Double {
        if (!a.isFinite() || !b.isFinite()) return 0.0
        return if (a >= b) a - b else b - a
    }

    /** 取当前计数只读快照；平均坡度按相邻格摊，空场返 0 不除零。 */
    fun snapshot(): TerrainStats {
        val avgSlope = if (adjacencyCount == 0L) 0.0 else slopeSum / adjacencyCount
        return TerrainStats(
            sampleCount = sampleCount,
            clampedCount = clampedCount,
            renormalizedCount = renormalizedCount,
            invalidCount = invalidCount,
            maxHeight = if (hasHeight) maxHeight else 0.0,
            minHeight = if (hasHeight) minHeight else 0.0,
            avgSlope = avgSlope,
        )
    }
}
