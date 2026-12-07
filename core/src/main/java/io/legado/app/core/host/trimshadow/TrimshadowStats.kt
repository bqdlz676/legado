package io.legado.app.core.host.trimshadow

/**
 * 投影判定只读累计统计：事件总数、放行、降级、空层、非法输入，
 * 以及触发描边、层数越界、负数输入、零层四项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 层数落在合法区间的次数。
 * @property degraded 层数越界的次数。
 * @property empty 层数为 0 的次数。
 * @property failed 裁边宽或层数为负的次数。
 * @property stroked 触发二次描边的细分计数。
 * @property layerOverflow 层数超过上限的细分计数。
 * @property negativeInput 裁边宽或层数为负的细分计数。
 * @property noLayer 层数为 0 的细分计数。
 */
data class TrimshadowStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val stroked: Long,
    val layerOverflow: Long,
    val negativeInput: Long,
    val noLayer: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: TrimshadowStats = TrimshadowStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "stroked" to stroked,
        "layerOverflow" to layerOverflow,
        "negativeInput" to negativeInput,
        "noLayer" to noLayer,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TrimshadowStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var stroked = 0L
    private var layerOverflow = 0L
    private var negativeInput = 0L
    private var noLayer = 0L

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

    /** 登记一次空层。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次触发描边。 */
    fun recordStroked() {
        stroked++
    }

    /** 登记一次层数越界。 */
    fun recordLayerOverflow() {
        layerOverflow++
    }

    /** 登记一次负数输入。 */
    fun recordNegativeInput() {
        negativeInput++
    }

    /** 登记一次零层。 */
    fun recordNoLayer() {
        noLayer++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TrimshadowStats =
        TrimshadowStats(events, ready, degraded, empty, failed, stroked, layerOverflow, negativeInput, noLayer)
}
