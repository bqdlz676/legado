package io.legado.app.core.host.readinggoal

/**
 * 阅读目标状态机只读累计统计：事件总数、被拒数、非法数、钳制数、日达成数、月达成数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 非法输入（负分钟数）的事件数
 * @param clamped 目标字段被钳制的次数
 * @param achieved 当日目标达成次数（同一天只计一次）
 * @param monthDone 读完本数达到月度目标的次数
 */
data class ReadingGoalStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val achieved: Long,
    val monthDone: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: ReadingGoalStats = ReadingGoalStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "achieved" to achieved.toInt(),
        "monthDone" to monthDone.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReadingGoalStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var achieved = 0L
    private var monthDone = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法输入（负分钟数）。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次目标字段钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次当日目标达成。 */
    fun recordAchieved() {
        achieved++
    }

    /** 登记一次月度目标达成。 */
    fun recordMonthDone() {
        monthDone++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReadingGoalStats = ReadingGoalStats(events, rejected, invalid, clamped, achieved, monthDone)
}
