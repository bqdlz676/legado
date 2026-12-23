package io.legado.app.core.host.goalstreak

/**
 * 连击只读累计统计：事件数、非法数、降级数、空态数、去重天数、当前连击、最长连击、断档日数。
 * 统计与判定分离：只累计上报，不参与连击口径。
 */
data class GoalstreakStats(
    val events: Long,
    val invalid: Long,
    val degraded: Long,
    val empty: Long,
    val sourceDays: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val breakCount: Int,
) {

    companion object {

        /** 空基线：计数归零、派生量为零，monoid 单位元。 */
        val Empty: GoalstreakStats = GoalstreakStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "sourceDays" to sourceDays,
        "currentStreak" to currentStreak,
        "longestStreak" to longestStreak,
        "breakCount" to breakCount,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外，外部改不动内部累计。 */
class GoalstreakStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var degraded = 0L
    private var empty = 0L
    private var sourceDays = 0
    private var currentStreak = 0
    private var longestStreak = 0
    private var breakCount = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events += 1L
    }

    /** 登记一次非法输入（全重复记录）。 */
    fun recordInvalid() {
        invalid += 1L
    }

    /** 登记一次降级判定（重复记录被跳过）。 */
    fun recordDegraded() {
        degraded += 1L
    }

    /** 登记一次空态（无源）。 */
    fun recordEmpty() {
        empty += 1L
    }

    /** 按最新快照刷新累计派生量。 */
    fun settle(state: StreakState) {
        sourceDays = state.coveredDays
        currentStreak = state.currentStreak
        longestStreak = state.longestStreak
        breakCount = state.breakDays.size
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalstreakStats = GoalstreakStats(
        events,
        invalid,
        degraded,
        empty,
        sourceDays,
        currentStreak,
        longestStreak,
        breakCount,
    )
}
