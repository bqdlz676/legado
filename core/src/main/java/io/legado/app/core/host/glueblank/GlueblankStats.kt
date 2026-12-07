package io.legado.app.core.host.glueblank

/**
 * 胶装空态只读累计统计：事件总数、放行、临界降级、空态、非法入参，以及
 * 书脊高为零、胶厚非法、页数为零、胶厚为零、书脊高为负、页数为负细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 三项参数均有效、可正常装订的次数。
 * @property degraded 胶厚为零、待补胶的次数。
 * @property empty 书脊高为零或页数为零的次数。
 * @property failed 参数为负数的次数。
 * @property heightZero 书脊高为零的细分计数。
 * @property thicknessIllegal 胶厚为负的细分计数。
 * @property pagesZero 页数为零的细分计数。
 * @property borderlineZero 胶厚为零的细分计数。
 * @property heightNegative 书脊高为负的细分计数。
 * @property pagesNegative 页数为负的细分计数。
 */
data class GlueblankStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val heightZero: Long,
    val thicknessIllegal: Long,
    val pagesZero: Long,
    val borderlineZero: Long,
    val heightNegative: Long,
    val pagesNegative: Long,
) {

    companion object {

        /** 空基线：十一项计数全部归零。 */
        val Empty: GlueblankStats = GlueblankStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events, "ready" to ready,
        "degraded" to degraded, "empty" to empty,
        "failed" to failed, "heightZero" to heightZero,
        "thicknessIllegal" to thicknessIllegal, "pagesZero" to pagesZero,
        "borderlineZero" to borderlineZero, "heightNegative" to heightNegative,
        "pagesNegative" to pagesNegative,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GlueblankStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var heightZero = 0L
    private var thicknessIllegal = 0L
    private var pagesZero = 0L
    private var borderlineZero = 0L
    private var heightNegative = 0L
    private var pagesNegative = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次临界降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空态。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法入参。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次书脊高为零。 */
    fun recordHeightZero() {
        heightZero++
    }

    /** 登记一次胶厚非法。 */
    fun recordThicknessIllegal() {
        thicknessIllegal++
    }

    /** 登记一次页数为零。 */
    fun recordPagesZero() {
        pagesZero++
    }

    /** 登记一次胶厚为零。 */
    fun recordBorderlineZero() {
        borderlineZero++
    }

    /** 登记一次书脊高为负。 */
    fun recordHeightNegative() {
        heightNegative++
    }

    /** 登记一次页数为负。 */
    fun recordPagesNegative() {
        pagesNegative++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GlueblankStats = GlueblankStats(
        events, ready, degraded, empty, failed,
        heightZero, thicknessIllegal, pagesZero,
        borderlineZero, heightNegative, pagesNegative,
    )
}
