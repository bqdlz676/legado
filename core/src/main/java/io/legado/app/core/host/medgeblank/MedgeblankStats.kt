package io.legado.app.core.host.medgeblank

/**
 * 空态判定只读累计统计：事件总数、放行、降级、空态、非法输入，
 * 以及页宽零、孔数零、封边零、复合空态、负数输入五项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 三项全为正、无空态的次数。
 * @property degraded 两项及以上为零的复合空态次数。
 * @property empty 仅一项为零的次数。
 * @property failed 任一输入为负的次数。
 * @property pageZero 页宽为零的细分计数。
 * @property holeZero 孔数为零的细分计数。
 * @property sealZero 封边宽为零的细分计数。
 * @property compound 复合空态的细分计数。
 * @property negativeInput 任一输入为负的细分计数。
 */
data class MedgeblankStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val pageZero: Long,
    val holeZero: Long,
    val sealZero: Long,
    val compound: Long,
    val negativeInput: Long,
) {

    companion object {

        /** 空基线：十项计数全部归零。 */
        val Empty: MedgeblankStats = MedgeblankStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "pageZero" to pageZero,
        "holeZero" to holeZero,
        "sealZero" to sealZero,
        "compound" to compound,
        "negativeInput" to negativeInput,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class MedgeblankStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var pageZero = 0L
    private var holeZero = 0L
    private var sealZero = 0L
    private var compound = 0L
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

    /** 登记一次页宽为零。 */
    fun recordPageZero() {
        pageZero++
    }

    /** 登记一次孔数为零。 */
    fun recordHoleZero() {
        holeZero++
    }

    /** 登记一次封边为零。 */
    fun recordSealZero() {
        sealZero++
    }

    /** 登记一次复合空态。 */
    fun recordCompound() {
        compound++
    }

    /** 登记一次负数输入。 */
    fun recordNegativeInput() {
        negativeInput++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MedgeblankStats =
        MedgeblankStats(events, ready, degraded, empty, failed, pageZero, holeZero, sealZero, compound, negativeInput)
}
