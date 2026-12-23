package io.legado.app.core.host.trimblank

/**
 * 裁边空态只读累计统计：事件总数、放行、降级、空页、非法输入，
 * 以及零页、裁边过大、圆角越界、非法输入四项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 三种空态均未命中、可正常裁边的次数。
 * @property degraded 裁边过大或圆角越界的次数。
 * @property empty 页宽或页高为 0 的次数。
 * @property failed 任一尺寸为负的次数。
 * @property zeroPage 页宽或页高为 0 的细分计数。
 * @property trimOversize 裁边吃满版心的细分计数。
 * @property cornerOverflow 圆角半径越界的细分计数。
 * @property illegal 任一尺寸为负的细分计数。
 */
data class TrimblankStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val zeroPage: Long,
    val trimOversize: Long,
    val cornerOverflow: Long,
    val illegal: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: TrimblankStats = TrimblankStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "zeroPage" to zeroPage,
        "trimOversize" to trimOversize,
        "cornerOverflow" to cornerOverflow,
        "illegal" to illegal,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TrimblankStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var zeroPage = 0L
    private var trimOversize = 0L
    private var cornerOverflow = 0L
    private var illegal = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空页。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次页尺寸为零。 */
    fun recordZeroPage() {
        zeroPage++
    }

    /** 登记一次裁边过大。 */
    fun recordTrimOversize() {
        trimOversize++
    }

    /** 登记一次圆角越界。 */
    fun recordCornerOverflow() {
        cornerOverflow++
    }

    /** 登记一次非法输入。 */
    fun recordIllegal() {
        illegal++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TrimblankStats =
        TrimblankStats(events, ready, degraded, empty, failed, zeroPage, trimOversize, cornerOverflow, illegal)
}
