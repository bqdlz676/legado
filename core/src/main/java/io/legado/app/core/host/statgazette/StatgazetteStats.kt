package io.legado.app.core.host.statgazette

/**
 * 卷册计数只读快照：纳入记录数、活跃天数、最长连续天、总页数。
 * 统计与判定分离：只累计上报，不参与汇总口径。
 */
data class StatgazetteStats(
    val records: Long,
    val activeDays: Int,
    val longestStreak: Int,
    val totalPages: Int,
) {

    companion object {

        /** 空基线：计数归零、派生量为零，monoid 单位元。 */
        val Empty: StatgazetteStats = StatgazetteStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "records" to records.toInt(),
        "activeDays" to activeDays,
        "longestStreak" to longestStreak,
        "totalPages" to totalPages,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class StatgazetteStatsRecorder {

    private var records = 0L
    private var activeDays = 0
    private var longestStreak = 0
    private var totalPages = 0

    fun recordEvent() {
    }

    fun recordRecords(count: Int) {
        records += count.toLong()
    }

    fun settleSummary(summary: GazetteSummary) {
        activeDays = summary.activeDays
        longestStreak = summary.longestStreak
        totalPages = summary.totalPages
    }

    fun recordInvalid() {
    }

    fun snapshot(): StatgazetteStats = StatgazetteStats(
        records,
        activeDays,
        longestStreak,
        totalPages,
    )
}
