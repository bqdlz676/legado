package io.legado.app.core.globe.sun2

/**
 * 太阳链路画像只读快照。
 *
 * @param calcCount 上报的太阳位置计算次数
 * @param noRiseCount 极夜（全天不升）次数
 * @param noSetCount 极昼（全天不落）次数
 * @param avgDeclination 历次上报赤纬均值；无记录时为 0，不除零
 */
data class SunStats(
    val calcCount: Long,
    val noRiseCount: Long,
    val noSetCount: Long,
    val avgDeclination: Double,
) {
    companion object {
        /** 空基线：四项归零。 */
        val Empty: SunStats = SunStats(0, 0, 0, 0.0)
    }
}

/**
 * 太阳计数累加器：逐次计算上报极昼/极夜标记与当日赤纬。
 *
 * 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
 * 不回引 sun2 算法类型，可独立复用。
 */
class SunStatsRecorder {

    private var calcCount = 0L
    private var noRiseCount = 0L
    private var noSetCount = 0L
    private var declSum = 0.0

    /**
     * 上报一次太阳位置计算。
     *
     * @param noRise 该次是否判极夜
     * @param noSet 该次是否判极昼
     * @param decl 当日太阳赤纬（度）
     */
    fun record(noRise: Boolean, noSet: Boolean, decl: Double) {
        calcCount++
        if (noRise) noRiseCount++
        if (noSet) noSetCount++
        declSum += decl
    }

    /** 取只读快照；平均赤纬按计算次数摊，零记录返 0。 */
    fun snapshot(): SunStats {
        val avg = if (calcCount == 0L) 0.0 else declSum / calcCount
        return SunStats(calcCount, noRiseCount, noSetCount, avg)
    }
}
