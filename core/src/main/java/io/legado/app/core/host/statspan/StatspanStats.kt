package io.legado.app.core.host.statspan

/**
 * 时段计数只读快照：事件数、源记录天数、窗口长度、活跃天数、窗口总分钟、峰值日。
 * 统计与判定分离：只累计上报，不参与聚合口径。
 */
data class StatspanStats(
    val events: Long,
    val sourceDays: Int,
    val windowDays: Int,
    val activeDays: Int,
    val totalMinutes: Int,
    val peakDay: Int,
) {

    companion object {

        /** 空基线：计数归零、派生量为零，峰值为 -1，monoid 单位元。 */
        val Empty: StatspanStats = StatspanStats(0, 0, 0, 0, 0, -1)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sourceDays" to sourceDays,
        "windowDays" to windowDays,
        "activeDays" to activeDays,
        "totalMinutes" to totalMinutes,
        "peakDay" to peakDay,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class StatspanStatsRecorder {

    private var events = 0L
    private var sourceDays = 0
    private var windowDays = 0
    private var activeDays = 0
    private var totalMinutes = 0
    private var peakDay = -1

    fun recordEvent() {
        events += 1L
    }

    fun recordSource(count: Int) {
        sourceDays = count
    }

    fun settleWindow(window: SpanWindow) {
        windowDays = window.windowDays
        activeDays = window.activeDays
        totalMinutes = window.totalMinutes
        peakDay = window.peakDay
    }

    fun recordInvalid() {
    }

    fun snapshot(): StatspanStats = StatspanStats(
        events,
        sourceDays,
        windowDays,
        activeDays,
        totalMinutes,
        peakDay,
    )
}
