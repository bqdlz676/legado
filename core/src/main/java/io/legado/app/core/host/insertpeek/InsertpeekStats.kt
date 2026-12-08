package io.legado.app.core.host.insertpeek

/**
 * 露出角热区只读累计统计：事件总数、放行、负坐标降级、无露出角、非法参数、
 * 命中次数、需放大热区次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 触点坐标非负、正常完成探测的次数。
 * @property degraded 触点为负、夹紧到原点的次数。
 * @property empty 伸出量为 0 的次数。
 * @property failed 参数非法（负伸出量 / 负角高 / 非正最小尺寸）的次数。
 * @property hit 触点落在可点区域内的次数。
 * @property enlarge 区域尺寸低于最小可点标准、需要放大热区的次数。
 */
data class InsertpeekStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val hit: Long,
    val enlarge: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: InsertpeekStats = InsertpeekStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "hit" to hit,
        "enlarge" to enlarge,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class InsertpeekStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var hit = 0L
    private var enlarge = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次负坐标降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次无露出角。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法参数。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次命中。 */
    fun recordHit() {
        hit++
    }

    /** 登记一次需放大热区。 */
    fun recordEnlarge() {
        enlarge++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): InsertpeekStats =
        InsertpeekStats(events, ready, degraded, empty, failed, hit, enlarge)
}
