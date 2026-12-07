package io.legado.app.core.host.searchflip

/**
 * 分页状态机只读累计统计：事件总数、被拒数、下一页次数、上一页次数、
 * 已服务页数、越界次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（页大小非正、负游标等）
 * @param nextCount Next 事件通过次数
 * @param prevCount Prev 事件通过次数
 * @param pagesServed 装配出非空当前页的次数
 * @param boundaryCrossed 游标落到或越过结果边界的次数
 */
data class SearchflipStats(
    val events: Long,
    val rejected: Long,
    val nextCount: Long,
    val prevCount: Long,
    val pagesServed: Long,
    val boundaryCrossed: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SearchflipStats = SearchflipStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "nextCount" to nextCount.toInt(),
        "prevCount" to prevCount.toInt(),
        "pagesServed" to pagesServed.toInt(),
        "boundaryCrossed" to boundaryCrossed.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchflipStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var nextCount = 0L
    private var prevCount = 0L
    private var pagesServed = 0L
    private var boundaryCrossed = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次通过的下一页。 */
    fun recordNext() {
        nextCount++
    }

    /** 登记一次通过的上一页。 */
    fun recordPrev() {
        prevCount++
    }

    /** 登记一次非空当前页装配。 */
    fun recordPageServed() {
        pagesServed++
    }

    /** 登记一次越界落点。 */
    fun recordBoundary() {
        boundaryCrossed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchflipStats =
        SearchflipStats(events, rejected, nextCount, prevCount, pagesServed, boundaryCrossed)
}
