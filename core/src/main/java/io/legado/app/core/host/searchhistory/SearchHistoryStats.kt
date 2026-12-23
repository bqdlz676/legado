package io.legado.app.core.host.searchhistory

/**
 * 历史状态机只读累计统计：事件总数、被拒数、合并数、逐出数、非法数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（空关键词、移除不存在词）
 * @param merged 重复归一键合并的次数（usedAtMs 刷新、hits +1）
 * @param evicted 超容量被逐出的条目数
 * @param invalid 非法配置次数（容量小于 5 回落 5；引用不存在对象）
 */
data class SearchHistoryStats(
    val events: Long,
    val rejected: Long,
    val merged: Long,
    val evicted: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SearchHistoryStats = SearchHistoryStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "merged" to merged.toInt(),
        "evicted" to evicted.toInt(),
        "invalid" to invalid.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchHistoryStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var merged = 0L
    private var evicted = 0L
    private var invalid = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次重复归一键合并。 */
    fun recordMerged() {
        merged++
    }

    /** 登记一次超容量逐出。 */
    fun recordEvicted() {
        evicted++
    }

    /** 登记一次非法配置 / 非法引用。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchHistoryStats =
        SearchHistoryStats(events, rejected, merged, evicted, invalid)
}
