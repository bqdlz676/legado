package io.legado.app.core.host.clipblank

/**
 * 空态判定只读累计统计：事件总数、可放行、上限降级、空正文、非法选区、
 * 正文为空次数、选区非法次数、上限为零次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 三种空态均未命中、可正常摘录的次数。
 * @property degraded 字数上限为非正数的次数。
 * @property empty 正文为空的次数。
 * @property failed 选区非法的次数。
 * @property bodyBlank 正文为空的细分计数。
 * @property selectionIllegal 选区非法的细分计数。
 * @property limitZero 上限为非正数的细分计数。
 */
data class ClipblankStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val bodyBlank: Long,
    val selectionIllegal: Long,
    val limitZero: Long,
) {

    companion object {

        /** 空基线：八项计数全部归零。 */
        val Empty: ClipblankStats = ClipblankStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "bodyBlank" to bodyBlank,
        "selectionIllegal" to selectionIllegal,
        "limitZero" to limitZero,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ClipblankStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var bodyBlank = 0L
    private var selectionIllegal = 0L
    private var limitZero = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次上限降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空正文。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法选区。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次正文为空。 */
    fun recordBodyBlank() {
        bodyBlank++
    }

    /** 登记一次选区非法。 */
    fun recordSelectionIllegal() {
        selectionIllegal++
    }

    /** 登记一次上限为零。 */
    fun recordLimitZero() {
        limitZero++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ClipblankStats =
        ClipblankStats(events, ready, degraded, empty, failed, bodyBlank, selectionIllegal, limitZero)
}
