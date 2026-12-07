package io.legado.app.core.host.goalweek

/**
 * 周汇总只读累计统计：事件数、非法数、降级数、空态数、去重天数、周总量、缺口日数、最佳日量。
 * 统计与判定分离：只累计上报，不参与周完成率口径。
 */
data class GoalweekStats(
    val events: Long,
    val invalid: Long,
    val degraded: Long,
    val empty: Long,
    val sourceDays: Int,
    val totalAmount: Int,
    val gapCount: Int,
    val bestAmount: Int,
) {

    companion object {

        /** 空基线：计数归零、派生量为零，monoid 单位元。 */
        val Empty: GoalweekStats = GoalweekStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "sourceDays" to sourceDays,
        "totalAmount" to totalAmount,
        "gapCount" to gapCount,
        "bestAmount" to bestAmount,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外，外部改不动内部累计。 */
class GoalweekStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var degraded = 0L
    private var empty = 0L
    private var sourceDays = 0
    private var totalAmount = 0
    private var gapCount = 0
    private var bestAmount = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events += 1L
    }

    /** 登记一次非法输入（负数）。 */
    fun recordInvalid() {
        invalid += 1L
    }

    /** 登记一次降级判定（重复记录或完成率越界）。 */
    fun recordDegraded() {
        degraded += 1L
    }

    /** 登记一次空态（无源或目标零）。 */
    fun recordEmpty() {
        empty += 1L
    }

    /** 按最新快照刷新累计派生量。 */
    fun settle(state: WeekState) {
        sourceDays = state.dayCount
        totalAmount = state.totalAmount
        gapCount = state.gapDays.size
        bestAmount = state.bestAmount
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalweekStats = GoalweekStats(
        events,
        invalid,
        degraded,
        empty,
        sourceDays,
        totalAmount,
        gapCount,
        bestAmount,
    )
}
