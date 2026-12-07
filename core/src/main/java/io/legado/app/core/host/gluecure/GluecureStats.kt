package io.legado.app.core.host.gluecure

/**
 * 固化计时只读累计统计：事件总数、可翻放行、仍在固化、尚未开始、非法入参，
 * 以及负时钟、时刻倒流、胶性非法、未开始、固化中、已固化细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 达到可翻阈值的次数。
 * @property degraded 已上胶但尚未达到阈值的次数。
 * @property empty 开始时刻为 0、尚未开始的次数。
 * @property failed 时钟非法或胶性非法的次数。
 * @property clockNegative 时刻为负数的细分计数。
 * @property backward 探测时刻早于开始时刻的细分计数。
 * @property kindIllegal 胶性不在 1..3 的细分计数。
 * @property notStarted 尚未开始的细分计数。
 * @property curing 固化中的细分计数。
 * @property cured 已固化的细分计数。
 */
data class GluecureStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val clockNegative: Long,
    val backward: Long,
    val kindIllegal: Long,
    val notStarted: Long,
    val curing: Long,
    val cured: Long,
) {

    companion object {

        /** 空基线：十一项计数全部归零。 */
        val Empty: GluecureStats = GluecureStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events, "ready" to ready,
        "degraded" to degraded, "empty" to empty,
        "failed" to failed, "clockNegative" to clockNegative,
        "backward" to backward, "kindIllegal" to kindIllegal,
        "notStarted" to notStarted, "curing" to curing,
        "cured" to cured,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GluecureStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var clockNegative = 0L
    private var backward = 0L
    private var kindIllegal = 0L
    private var notStarted = 0L
    private var curing = 0L
    private var cured = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次可翻放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次固化中降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次尚未开始。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法入参。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次负时钟。 */
    fun recordClockNegative() {
        clockNegative++
    }

    /** 登记一次时刻倒流。 */
    fun recordBackward() {
        backward++
    }

    /** 登记一次胶性非法。 */
    fun recordKindIllegal() {
        kindIllegal++
    }

    /** 登记一次尚未开始细分。 */
    fun recordNotStarted() {
        notStarted++
    }

    /** 登记一次固化中细分。 */
    fun recordCuring() {
        curing++
    }

    /** 登记一次已固化细分。 */
    fun recordCured() {
        cured++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GluecureStats = GluecureStats(
        events, ready, degraded, empty, failed,
        clockNegative, backward, kindIllegal, notStarted,
        curing, cured,
    )
}
