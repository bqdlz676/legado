package io.legado.app.core.host.goalbadge

/**
 * 徽章判定只读累计统计：事件总数、非法数、钳制数、重复命中次数、新授予总数、判定轮次。
 *
 * 为什么独立于判定：统计只做累计上报，不参与阈值比对；两个口径分开，
 * 避免「为了统计好看」反过来改徽章规则。
 *
 * @param events 进入状态机的事件总数
 * @param invalid 非法输入（负数）的事件数
 * @param clamped 字段被钳制到上界的次数
 * @param duplicates 已命中但早已授予、本次不重复入账的次数
 * @param badgesEarned 累计新授予徽章数（去重后）
 * @param evaluations 完成判定的轮次
 */
data class GoalbadgeStats(
    val events: Long,
    val invalid: Long,
    val clamped: Long,
    val duplicates: Long,
    val badgesEarned: Long,
    val evaluations: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: GoalbadgeStats = GoalbadgeStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "duplicates" to duplicates.toInt(),
        "badgesEarned" to badgesEarned.toInt(),
        "evaluations" to evaluations.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GoalbadgeStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var duplicates = 0L
    private var badgesEarned = 0L
    private var evaluations = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次字段钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次重复命中（不重复入账）。 */
    fun recordDuplicate() {
        duplicates++
    }

    /** 登记一枚新授予徽章。 */
    fun recordBadgeEarned() {
        badgesEarned++
    }

    /** 登记一轮判定完成。 */
    fun recordEvaluation() {
        evaluations++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GoalbadgeStats = GoalbadgeStats(events, invalid, clamped, duplicates, badgesEarned, evaluations)
}
