package io.legado.app.core.host.statstreak

/**
 * 连读计数只读快照：事件数、源记录天数、当前连读、历史最长连读、断档日数。
 * 统计与判定分离：只累计上报，不参与连读口径。
 */
data class StatstreakStats(
    val events: Long,
    val sourceDays: Int,
    val currentStreak: Int,
    val longestStreak: Int,
    val breakCount: Int,
) {

    companion object {

        /** 空基线：计数归零、派生量为零，monoid 单位元。 */
        val Empty: StatstreakStats = StatstreakStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sourceDays" to sourceDays,
        "currentStreak" to currentStreak,
        "longestStreak" to longestStreak,
        "breakCount" to breakCount,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class StatstreakStatsRecorder {

    private var events = 0L
    private var sourceDays = 0
    private var currentStreak = 0
    private var longestStreak = 0
    private var breakCount = 0

    fun recordEvent() {
        events += 1L
    }

    fun recordSource(count: Int) {
        sourceDays = count
    }

    fun settleSnapshot(snapshot: StreakSnapshot) {
        currentStreak = snapshot.currentStreak
        longestStreak = snapshot.longestStreak
        breakCount = snapshot.breakDays.size
    }

    fun recordInvalid() {
    }

    fun snapshot(): StatstreakStats = StatstreakStats(
        events,
        sourceDays,
        currentStreak,
        longestStreak,
        breakCount,
    )
}
