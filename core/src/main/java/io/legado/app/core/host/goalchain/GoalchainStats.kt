package io.legado.app.core.host.goalchain

/**
 * 连读链只读累计统计：事件总数、非法数、被拒数、漏读天数、连读增长次数、大段断层次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与连读计算；两个口径分开，
 * 避免「为了统计好看」反过来改断链规则。
 *
 * @param events 进入状态机的事件总数
 * @param invalid 非法输入（负序号 / 序号回退重复）的事件数
 * @param rejected 被规则拦截的事件数
 * @param missDays 记录为未读的天数
 * @param streakGrown 当前连读段较上一帧增长的次数
 * @param longAbsence 相邻记录间隔超过三十天的大段断层次数
 */
data class GoalchainStats(
    val events: Long,
    val invalid: Long,
    val rejected: Long,
    val missDays: Long,
    val streakGrown: Long,
    val longAbsence: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: GoalchainStats = GoalchainStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "rejected" to rejected.toInt(),
        "missDays" to missDays.toInt(),
        "streakGrown" to streakGrown.toInt(),
        "longAbsence" to longAbsence.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GoalchainStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var rejected = 0L
    private var missDays = 0L
    private var streakGrown = 0L
    private var longAbsence = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次漏读日。 */
    fun recordMissDay() {
        missDays++
    }

    /** 登记一次连读增长。 */
    fun recordStreakGrown() {
        streakGrown++
    }

    /** 登记一次大段断层。 */
    fun recordLongAbsence() {
        longAbsence++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalchainStats = GoalchainStats(events, invalid, rejected, missDays, streakGrown, longAbsence)
}
