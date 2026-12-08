package io.legado.app.core.host.trimedge

/**
 * 裁边判定只读累计统计：事件总数、放行、降级、空页、非法输入，
 * 以及过窄、零页、裁边吃满、负数输入四项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 版心宽达到下限、可正常排版的次数。
 * @property degraded 版心过窄或裁边吃满版心的次数。
 * @property empty 页宽或页高为 0 的次数。
 * @property failed 任一尺寸为负的次数。
 * @property narrow 版心宽小于 200 的细分计数。
 * @property zeroPage 页宽或页高为 0 的细分计数。
 * @property overflow 两倍裁边宽吃满页宽或页高的细分计数。
 * @property negativeInput 任一尺寸为负的细分计数。
 */
data class TrimedgeStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val narrow: Long,
    val zeroPage: Long,
    val overflow: Long,
    val negativeInput: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: TrimedgeStats = TrimedgeStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "narrow" to narrow,
        "zeroPage" to zeroPage,
        "overflow" to overflow,
        "negativeInput" to negativeInput,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TrimedgeStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var narrow = 0L
    private var zeroPage = 0L
    private var overflow = 0L
    private var negativeInput = 0L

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

    /** 登记一次版心过窄。 */
    fun recordNarrow() {
        narrow++
    }

    /** 登记一次页尺寸为零。 */
    fun recordZeroPage() {
        zeroPage++
    }

    /** 登记一次裁边吃满版心。 */
    fun recordOverflow() {
        overflow++
    }

    /** 登记一次负数输入。 */
    fun recordNegativeInput() {
        negativeInput++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TrimedgeStats =
        TrimedgeStats(events, ready, degraded, empty, failed, narrow, zeroPage, overflow, negativeInput)
}
