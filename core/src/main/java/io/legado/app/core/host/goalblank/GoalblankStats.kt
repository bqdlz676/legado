package io.legado.app.core.host.goalblank

/**
 * 空态识别只读累计统计：事件数、非法数、矛盾数、三类空态命中次数。
 * 统计与判定分离：只累计上报，不参与空态口径。
 */
data class GoalblankStats(
    val events: Long,
    val invalid: Long,
    val degraded: Long,
    val firstUse: Long,
    val goalZero: Long,
    val weekAllZero: Long,
) {

    companion object {

        /** 空基线：计数归零，monoid 单位元。 */
        val Empty: GoalblankStats = GoalblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "degraded" to degraded.toInt(),
        "firstUse" to firstUse.toInt(),
        "goalZero" to goalZero.toInt(),
        "weekAllZero" to weekAllZero.toInt(),
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外，外部改不动内部累计。 */
class GoalblankStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var degraded = 0L
    private var firstUse = 0L
    private var goalZero = 0L
    private var weekAllZero = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events += 1L
    }

    /** 登记一次非法输入（负数）。 */
    fun recordInvalid() {
        invalid += 1L
    }

    /** 登记一次信号矛盾判定。 */
    fun recordDegraded() {
        degraded += 1L
    }

    /** 登记一次首次使用空态。 */
    fun recordFirstUse() {
        firstUse += 1L
    }

    /** 登记一次目标为零空态。 */
    fun recordGoalZero() {
        goalZero += 1L
    }

    /** 登记一次全零周空态。 */
    fun recordWeekAllZero() {
        weekAllZero += 1L
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalblankStats = GoalblankStats(
        events,
        invalid,
        degraded,
        firstUse,
        goalZero,
        weekAllZero,
    )
}
