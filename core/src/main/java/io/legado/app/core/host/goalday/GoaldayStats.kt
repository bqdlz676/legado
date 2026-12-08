package io.legado.app.core.host.goalday

/**
 * 当日目标只读累计统计：事件数、非法数、达标次数、钳制次数、空态次数、峰值完成率。
 * 统计与判定分离：只累计上报，不参与完成率口径。
 */
data class GoaldayStats(
    val events: Long,
    val invalid: Long,
    val met: Long,
    val degraded: Long,
    val empty: Long,
    val peakRate: Int,
) {

    companion object {

        /** 空基线：计数归零、派生量为零，monoid 单位元。 */
        val Empty: GoaldayStats = GoaldayStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "met" to met.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "peakRate" to peakRate,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外，外部改不动内部累计。 */
class GoaldayStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var met = 0L
    private var degraded = 0L
    private var empty = 0L
    private var peakRate = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events += 1L
    }

    /** 登记一次非法输入（负数）。 */
    fun recordInvalid() {
        invalid += 1L
    }

    /** 登记一次达标判定。 */
    fun recordMet() {
        met += 1L
    }

    /** 登记一次完成率越界钳制。 */
    fun recordDegraded() {
        degraded += 1L
    }

    /** 登记一次目标全空空态。 */
    fun recordEmpty() {
        empty += 1L
    }

    /** 按最新快照刷新峰值完成率。 */
    fun settle(state: DayState) {
        if (state.ratePerMille > peakRate) {
            peakRate = state.ratePerMille
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoaldayStats = GoaldayStats(events, invalid, met, degraded, empty, peakRate)
}
