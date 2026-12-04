package io.legado.app.core.a2.march2

/**
 * 行军画像只读快照。
 *
 * @param routeCount 上报路线条数
 * @param totalDistance 折线总里程累加
 * @param degenerateCount 相邻重合去重（degenerate）路线数
 * @param starvedCount 补给耗尽（starved）程数
 * @param invalidCount 路线或日程口径非法被兜底（invalid）次数
 * @param avgSchedule 平均日程（天）；无记录为 0，不除零
 */
data class MarchStats(
    val routeCount: Long,
    val totalDistance: Double,
    val degenerateCount: Long,
    val starvedCount: Long,
    val invalidCount: Long,
    val avgSchedule: Double,
) {

    companion object {
        /** 空基线：计数归零、里程与均值为 0，避免下游对 null 快照拆字段。 */
        val Empty: MarchStats = MarchStats(0, 0.0, 0, 0, 0, 0.0)
    }
}

/**
 * 行军累加器：路线与日程结果同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么里程只累加有效路线：非法返空的路线长度为 0，混进里程不影响和，但若按
 * 路线数摊平均里程会拉低均值；这里里程与计数分开记，均值日程按程数摊。
 */
class MarchStatsRecorder {

    private var routeCount = 0L
    private var totalDistance = 0.0
    private var degenerateCount = 0L
    private var starvedCount = 0L
    private var invalidCount = 0L
    private var scheduleSum = 0
    private var marchCount = 0L

    /**
     * 上报一条路线与对应日程推进：累计里程、标记计数与日程天数。
     */
    fun record(route: RoutePath, pace: PaceResult) {
        routeCount++
        totalDistance += route.length
        if (route.degenerate) degenerateCount++
        if (pace.starved) starvedCount++
        if (route.invalid || pace.invalid) invalidCount++

        marchCount++
        scheduleSum += pace.days
    }

    /** 取当前计数只读快照；平均日程按程数摊，零记录返 0，不除零。 */
    fun snapshot(): MarchStats {
        val avg = if (marchCount == 0L) 0.0 else scheduleSum.toDouble() / marchCount
        return MarchStats(
            routeCount = routeCount,
            totalDistance = totalDistance,
            degenerateCount = degenerateCount,
            starvedCount = starvedCount,
            invalidCount = invalidCount,
            avgSchedule = avg,
        )
    }
}
