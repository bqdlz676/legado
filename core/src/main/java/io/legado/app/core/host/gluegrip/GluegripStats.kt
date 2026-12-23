package io.legado.app.core.host.gluegrip

/**
 * 拉力承力只读累计统计：事件总数、承力达标、脱页风险、空页数、非法入参，
 * 以及拉力越界、页数为负、页数为零、脱页风险、承力稳固细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 每页承力达到下限的次数。
 * @property degraded 每页承力低于下限、有脱页风险的次数。
 * @property empty 页数为零的次数。
 * @property failed 拉力越界或页数为负的次数。
 * @property forceOutOfRange 拉力不在 0..1000 的细分计数。
 * @property pagesNegative 页数为负的细分计数。
 * @property pagesZero 页数为零的细分计数。
 * @property detachedRisk 脱页风险的细分计数。
 * @property holdsFirm 承力稳固的细分计数。
 */
data class GluegripStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val forceOutOfRange: Long,
    val pagesNegative: Long,
    val pagesZero: Long,
    val detachedRisk: Long,
    val holdsFirm: Long,
) {

    companion object {

        /** 空基线：十项计数全部归零。 */
        val Empty: GluegripStats = GluegripStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events, "ready" to ready,
        "degraded" to degraded, "empty" to empty,
        "failed" to failed, "forceOutOfRange" to forceOutOfRange,
        "pagesNegative" to pagesNegative, "pagesZero" to pagesZero,
        "detachedRisk" to detachedRisk, "holdsFirm" to holdsFirm,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GluegripStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var forceOutOfRange = 0L
    private var pagesNegative = 0L
    private var pagesZero = 0L
    private var detachedRisk = 0L
    private var holdsFirm = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次承力达标。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次脱页风险降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空页数。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法入参。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次拉力越界。 */
    fun recordForceOutOfRange() {
        forceOutOfRange++
    }

    /** 登记一次页数为负。 */
    fun recordPagesNegative() {
        pagesNegative++
    }

    /** 登记一次页数为零。 */
    fun recordPagesZero() {
        pagesZero++
    }

    /** 登记一次脱页风险细分。 */
    fun recordDetachedRisk() {
        detachedRisk++
    }

    /** 登记一次承力稳固细分。 */
    fun recordHoldsFirm() {
        holdsFirm++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GluegripStats = GluegripStats(
        events, ready, degraded, empty, failed,
        forceOutOfRange, pagesNegative, pagesZero,
        detachedRisk, holdsFirm,
    )
}
