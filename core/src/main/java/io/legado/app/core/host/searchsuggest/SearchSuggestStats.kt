package io.legado.app.core.host.searchsuggest

/**
 * 建议状态机只读累计统计：事件总数、被拒数、排序数、兜底置后数、超时数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（本包事件集无拒绝路径，恒 0，契约对齐留位）
 * @param ordered 结果集执行确定性排序的次数
 * @param deprioritized 非当前关键词前缀条目被兜底置后的条数
 * @param timedOut 建议等待超时次数
 */
data class SearchSuggestStats(
    val events: Long,
    val rejected: Long,
    val ordered: Long,
    val deprioritized: Long,
    val timedOut: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SearchSuggestStats = SearchSuggestStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "ordered" to ordered.toInt(),
        "deprioritized" to deprioritized.toInt(),
        "timedOut" to timedOut.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchSuggestStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var ordered = 0L
    private var deprioritized = 0L
    private var timedOut = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截（预留，本包不调用）。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次结果排序。 */
    fun recordOrdered() {
        ordered++
    }

    /** 登记一条非前缀条目兜底置后。 */
    fun recordDeprioritized() {
        deprioritized++
    }

    /** 登记一次等待超时。 */
    fun recordTimedOut() {
        timedOut++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchSuggestStats =
        SearchSuggestStats(events, rejected, ordered, deprioritized, timedOut)
}
