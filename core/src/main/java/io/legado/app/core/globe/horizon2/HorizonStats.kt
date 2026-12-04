package io.legado.app.core.globe.horizon2

/**
 * 地平坐标链路画像只读快照。
 *
 * @param altitudeCount 上报的高度角计算次数
 * @param extremeCount 贴近天顶/地下的极值次数（|h| ≥ 89°）
 * @param avgAltitude 历次上报高度角均值；无记录时为 0，不除零
 */
data class HorizonStats(
    val altitudeCount: Long,
    val extremeCount: Long,
    val avgAltitude: Double,
) {
    companion object {
        /** 空基线：三项归零。 */
        val Empty: HorizonStats = HorizonStats(0, 0, 0.0)
    }
}

/**
 * 地平计数累加器：逐次高度角上报极值标记与仰角。
 *
 * 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
 * 不回引 horizon2 算法类型，可独立复用。
 */
class HorizonStatsRecorder {

    /** 极值阈值（度）：|高度角| 达到该值视为贴近天顶/地下。 */
    private val extremeLimit = 89.0

    private var altitudeCount = 0L
    private var extremeCount = 0L
    private var altSum = 0.0

    /**
     * 上报一次高度角计算。
     *
     * @param altitude 该次高度角（度）
     */
    fun record(altitude: Double) {
        altitudeCount++
        if (altitude >= extremeLimit || altitude <= -extremeLimit) extremeCount++
        altSum += altitude
    }

    /** 取只读快照；平均高度角按次数摊，零记录返 0。 */
    fun snapshot(): HorizonStats {
        val avg = if (altitudeCount == 0L) 0.0 else altSum / altitudeCount
        return HorizonStats(altitudeCount, extremeCount, avg)
    }
}
