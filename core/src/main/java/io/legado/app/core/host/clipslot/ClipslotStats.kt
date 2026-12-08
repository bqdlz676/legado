package io.legado.app.core.host.clipslot

/**
 * 选区拆分只读累计统计：事件总数、放行、越界夹紧降级、空选区、非法分段、
 * 跨段次数、夹紧次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 选区落在分段范围内、正常拆分的次数。
 * @property degraded 选区越界、夹紧后继续拆分的次数。
 * @property empty 分段总长为 0 或夹紧后选区为空的次数。
 * @property failed 存在负长度分段的次数。
 * @property multiSegment 一次命中两段及以上的次数。
 * @property clamped 发生过起止夹紧的次数。
 */
data class ClipslotStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val multiSegment: Long,
    val clamped: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: ClipslotStats = ClipslotStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "multiSegment" to multiSegment,
        "clamped" to clamped,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ClipslotStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var multiSegment = 0L
    private var clamped = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次越界降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空选区。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法分段。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次跨段命中。 */
    fun recordMultiSegment() {
        multiSegment++
    }

    /** 登记一次夹紧。 */
    fun recordClamped() {
        clamped++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ClipslotStats =
        ClipslotStats(events, ready, degraded, empty, failed, multiSegment, clamped)
}
