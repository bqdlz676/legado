package io.legado.app.core.globe.coord2

/**
 * 坐标链路画像只读快照。
 *
 * @param normalizeCount 上报的归一化次数
 * @param invalidCount 判 invalid（NaN/±Inf）次数
 * @param wrapCount 经度发生 ±180 折算次数
 * @param avgDistance 历次上报距离均值；无记录时为 0，不除零
 */
data class CoordStats(
    val normalizeCount: Long,
    val invalidCount: Long,
    val wrapCount: Long,
    val avgDistance: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: CoordStats = CoordStats(0, 0, 0, 0.0)
    }
}

/**
 * 坐标计数累加器：逐次归一化/测距上报有效性、折算标记与距离。
 *
 * 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
 * 不回引 coord2 算法类型，可独立复用。
 */
class CoordStatsRecorder {

    private var normalizeCount = 0L
    private var invalidCount = 0L
    private var wrapCount = 0L
    private var distanceSum = 0.0

    /**
     * 上报一次坐标处理结果。
     *
     * @param invalid 该次输入是否判 invalid
     * @param wrapped 经度是否发生整周折算
     * @param distance 该次测距结果（量纲随调用方半径）
     */
    fun record(invalid: Boolean, wrapped: Boolean, distance: Double) {
        normalizeCount++
        if (invalid) invalidCount++
        if (wrapped) wrapCount++
        distanceSum += distance
    }

    /** 取只读快照；平均距离按归一化次数摊，零记录返 0。 */
    fun snapshot(): CoordStats {
        val avg = if (normalizeCount == 0L) 0.0 else distanceSum / normalizeCount
        return CoordStats(normalizeCount, invalidCount, wrapCount, avg)
    }
}
