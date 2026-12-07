package io.legado.app.core.host.medgeseal

/**
 * 封边耗材只读累计统计：事件总数、放行、降级、空态、非法输入，
 * 以及够用、不足、零输入、负数输入四项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 总长在上限内、可正常下料的次数。
 * @property degraded 耗材总长超出上限的次数。
 * @property empty 封边宽、页数或上限为 0 的次数。
 * @property failed 任一输入为负的次数。
 * @property enough 耗材够用的细分计数。
 * @property short 耗材不足的细分计数。
 * @property zero 任一输入为零的细分计数。
 * @property negativeInput 任一输入为负的细分计数。
 */
data class MedgesealStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val enough: Long,
    val short: Long,
    val zero: Long,
    val negativeInput: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: MedgesealStats = MedgesealStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "enough" to enough,
        "short" to short,
        "zero" to zero,
        "negativeInput" to negativeInput,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class MedgesealStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var enough = 0L
    private var short = 0L
    private var zero = 0L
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

    /** 登记一次耗材够用。 */
    fun recordEnough() {
        enough++
    }

    /** 登记一次耗材不足。 */
    fun recordShort() {
        short++
    }

    /** 登记一次零输入。 */
    fun recordZero() {
        zero++
    }

    /** 登记一次负数输入。 */
    fun recordNegativeInput() {
        negativeInput++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MedgesealStats =
        MedgesealStats(events, ready, degraded, empty, failed, enough, short, zero, negativeInput)
}
