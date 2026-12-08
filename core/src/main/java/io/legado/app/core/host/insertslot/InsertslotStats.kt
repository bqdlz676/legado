package io.legado.app.core.host.insertslot

/**
 * 槽位容限只读累计统计：事件总数、放行、溢出降级、零夹页、非法参数、
 * 超容量次数、建议抽出的索引总数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 请求份数不超过容量的次数。
 * @property degraded 请求份数超出容量、给出抽出建议的次数。
 * @property empty 夹页数为 0 的次数。
 * @property failed 参数非法（负书脊厚、非正单页厚、负夹页数）的次数。
 * @property overCapacity 发生超容量规划的次数。
 * @property suggestedRemoval 累计建议抽出的索引条数。
 */
data class InsertslotStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val overCapacity: Long,
    val suggestedRemoval: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: InsertslotStats = InsertslotStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "overCapacity" to overCapacity,
        "suggestedRemoval" to suggestedRemoval,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class InsertslotStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var overCapacity = 0L
    private var suggestedRemoval = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次溢出降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次零夹页。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法参数。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次超容量规划。 */
    fun recordOverCapacity() {
        overCapacity++
    }

    /** 按条数登记一次建议抽出索引。 */
    fun recordSuggestedRemoval(count: Int) {
        suggestedRemoval += count
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): InsertslotStats =
        InsertslotStats(events, ready, degraded, empty, failed, overCapacity, suggestedRemoval)
}
