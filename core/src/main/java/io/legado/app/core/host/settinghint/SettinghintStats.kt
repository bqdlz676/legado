package io.legado.app.core.host.settinghint

/**
 * 提示状态机只读累计统计：事件总数、被拒数、三档上屏数、截断丢弃数、访问记录数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改混排规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（如时刻非正、截断上限非正）
 * @param prefixPicks 前缀候选上屏条数
 * @param recentPicks 最近访问上屏条数
 * @param suggestPicks 普通建议上屏条数
 * @param droppedTail 超出截断上限被丢弃的候选条数
 * @param visits 累计记录的最近访问次数
 */
data class SettinghintStats(
    val events: Long,
    val rejected: Long,
    val prefixPicks: Long,
    val recentPicks: Long,
    val suggestPicks: Long,
    val droppedTail: Long,
    val visits: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: SettinghintStats = SettinghintStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "prefixPicks" to prefixPicks.toInt(),
        "recentPicks" to recentPicks.toInt(),
        "suggestPicks" to suggestPicks.toInt(),
        "droppedTail" to droppedTail.toInt(),
        "visits" to visits.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SettinghintStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var prefixPicks = 0L
    private var recentPicks = 0L
    private var suggestPicks = 0L
    private var droppedTail = 0L
    private var visits = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一条前缀候选上屏。 */
    fun recordPrefix() {
        prefixPicks++
    }

    /** 登记一条最近访问上屏。 */
    fun recordRecent() {
        recentPicks++
    }

    /** 登记一条普通建议上屏。 */
    fun recordSuggest() {
        suggestPicks++
    }

    /** 登记一条被截断丢弃的候选。 */
    fun recordDropped() {
        droppedTail++
    }

    /** 登记一次访问记录。 */
    fun recordVisit() {
        visits++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SettinghintStats =
        SettinghintStats(events, rejected, prefixPicks, recentPicks, suggestPicks, droppedTail, visits)
}
