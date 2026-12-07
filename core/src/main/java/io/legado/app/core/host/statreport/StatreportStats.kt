package io.legado.app.core.host.statreport

/**
 * 报告计数只读快照：事件数、有效指标数、上升 / 下降 / 持平 / 不可比计数。
 * 统计与判定分离：只累计上报，不参与环比口径。
 */
data class StatreportStats(
    val events: Long,
    val metricCount: Int,
    val upCount: Int,
    val downCount: Int,
    val flatCount: Int,
    val noneCount: Int,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: StatreportStats = StatreportStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "metricCount" to metricCount,
        "upCount" to upCount,
        "downCount" to downCount,
        "flatCount" to flatCount,
        "noneCount" to noneCount,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class StatreportStatsRecorder {

    private var events = 0L
    private var metricCount = 0
    private var upCount = 0
    private var downCount = 0
    private var flatCount = 0
    private var noneCount = 0

    fun recordEvent() {
        events += 1L
    }

    fun recordSource(count: Int) {
        metricCount = count
    }

    fun settleCard(card: ReportCard) {
        upCount = 0
        downCount = 0
        flatCount = 0
        noneCount = 0
        for (delta in card.deltas) {
            when (delta.trend) {
                Trend.Up -> upCount += 1
                Trend.Down -> downCount += 1
                Trend.Flat -> flatCount += 1
                Trend.None -> noneCount += 1
            }
        }
    }

    fun recordInvalid() {
    }

    fun snapshot(): StatreportStats = StatreportStats(
        events,
        metricCount,
        upCount,
        downCount,
        flatCount,
        noneCount,
    )
}
