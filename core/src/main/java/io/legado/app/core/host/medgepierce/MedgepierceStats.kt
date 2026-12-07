package io.legado.app.core.host.medgepierce

/**
 * 孔位排布只读累计统计：事件总数、放行、降级、空态、非法输入，
 * 以及单孔、需加孔、纵向吃满、零输入、负数输入五项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 孔位间距为正、可正常排布的次数。
 * @property degraded 间距非正的次数。
 * @property empty 孔数、页高或总宽为 0 的次数。
 * @property failed 任一输入为负的次数。
 * @property singleHole 仅一个装订孔的细分计数。
 * @property extraHole 单孔承担总宽超阈值、需加孔的细分计数。
 * @property overflow 纵向间距吃满的细分计数。
 * @property zeroHole 孔数为 0 的细分计数。
 * @property negativeInput 任一输入为负的细分计数。
 */
data class MedgepierceStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val singleHole: Long,
    val extraHole: Long,
    val overflow: Long,
    val zeroHole: Long,
    val negativeInput: Long,
) {

    companion object {

        /** 空基线：十项计数全部归零。 */
        val Empty: MedgepierceStats = MedgepierceStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "singleHole" to singleHole,
        "extraHole" to extraHole,
        "overflow" to overflow,
        "zeroHole" to zeroHole,
        "negativeInput" to negativeInput,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class MedgepierceStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var singleHole = 0L
    private var extraHole = 0L
    private var overflow = 0L
    private var zeroHole = 0L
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

    /** 登记一次空态。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次单孔排布。 */
    fun recordSingleHole() {
        singleHole++
    }

    /** 登记一次需加孔。 */
    fun recordExtraHole() {
        extraHole++
    }

    /** 登记一次纵向吃满。 */
    fun recordOverflow() {
        overflow++
    }

    /** 登记一次孔数为零。 */
    fun recordZeroHole() {
        zeroHole++
    }

    /** 登记一次负数输入。 */
    fun recordNegativeInput() {
        negativeInput++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MedgepierceStats =
        MedgepierceStats(events, ready, degraded, empty, failed, singleHole, extraHole, overflow, zeroHole, negativeInput)
}
