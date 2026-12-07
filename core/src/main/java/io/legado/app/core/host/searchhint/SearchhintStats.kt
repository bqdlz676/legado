package io.legado.app.core.host.searchhint

/**
 * 提示状态机只读累计统计：事件总数、被拒数、三档命中数、截断丢弃数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改打分规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（如截断上限非正）
 * @param prefixHits 前缀命中条数
 * @param containHits 包含命中条数
 * @param initialHits 拼音首字母命中条数
 * @param droppedTail 超出截断上限被丢弃的命中条数
 */
data class SearchhintStats(
    val events: Long,
    val rejected: Long,
    val prefixHits: Long,
    val containHits: Long,
    val initialHits: Long,
    val droppedTail: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SearchhintStats = SearchhintStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "prefixHits" to prefixHits.toInt(),
        "containHits" to containHits.toInt(),
        "initialHits" to initialHits.toInt(),
        "droppedTail" to droppedTail.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchhintStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var prefixHits = 0L
    private var containHits = 0L
    private var initialHits = 0L
    private var droppedTail = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一条前缀命中。 */
    fun recordPrefix() {
        prefixHits++
    }

    /** 登记一条包含命中。 */
    fun recordContain() {
        containHits++
    }

    /** 登记一条首字母命中。 */
    fun recordInitial() {
        initialHits++
    }

    /** 登记一条被截断丢弃的命中。 */
    fun recordDropped() {
        droppedTail++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchhintStats =
        SearchhintStats(events, rejected, prefixHits, containHits, initialHits, droppedTail)
}
