package io.legado.app.core.host.medgecut

/**
 * 切边判定只读累计统计：事件总数、放行、降级、空页、非法输入，
 * 以及齐切、毛边、斜切、吃满、零页、负数输入六项细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 切后宽高为正、可正常下刀的次数。
 * @property degraded 双边废料吃满页宽或页高的次数。
 * @property empty 页宽或页高为 0 的次数。
 * @property failed 任一尺寸为负的次数。
 * @property straight 齐切命中次数。
 * @property deckle 毛边命中次数。
 * @property bevel 斜切命中次数。
 * @property overflow 废料吃满版心的细分计数。
 * @property zeroPage 页宽或页高为 0 的细分计数。
 * @property negativeInput 任一尺寸为负的细分计数。
 */
data class MedgecutStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val straight: Long,
    val deckle: Long,
    val bevel: Long,
    val overflow: Long,
    val zeroPage: Long,
    val negativeInput: Long,
) {

    companion object {

        /** 空基线：十一项计数全部归零。 */
        val Empty: MedgecutStats = MedgecutStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "straight" to straight,
        "deckle" to deckle,
        "bevel" to bevel,
        "overflow" to overflow,
        "zeroPage" to zeroPage,
        "negativeInput" to negativeInput,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class MedgecutStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var straight = 0L
    private var deckle = 0L
    private var bevel = 0L
    private var overflow = 0L
    private var zeroPage = 0L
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

    /** 登记一次齐切。 */
    fun recordStraight() {
        straight++
    }

    /** 登记一次毛边。 */
    fun recordDeckle() {
        deckle++
    }

    /** 登记一次斜切。 */
    fun recordBevel() {
        bevel++
    }

    /** 登记一次废料吃满版心。 */
    fun recordOverflow() {
        overflow++
    }

    /** 登记一次页尺寸为零。 */
    fun recordZeroPage() {
        zeroPage++
    }

    /** 登记一次负数输入。 */
    fun recordNegativeInput() {
        negativeInput++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MedgecutStats =
        MedgecutStats(events, ready, degraded, empty, failed, straight, deckle, bevel, overflow, zeroPage, negativeInput)
}
