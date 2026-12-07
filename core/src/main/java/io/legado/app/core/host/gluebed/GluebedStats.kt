package io.legado.app.core.host.gluebed

/**
 * 上胶量只读累计统计：事件总数、放行、欠胶降级、空页数、非法入参，以及
 * 负数入参、页数为零、厚度欠浸、厚度达标四类细分计数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 厚度达到浸胶下限、可压合的次数。
 * @property degraded 厚度不足、书芯浸胶不够的次数。
 * @property empty 页数为非正数的次数。
 * @property failed 书脊高或上胶厚为负数的次数。
 * @property illegalNegative 负数入参的细分计数。
 * @property pagesZero 页数为零的细分计数。
 * @property soakedThin 厚度欠浸的细分计数。
 * @property soakedOk 厚度达标的细分计数。
 */
data class GluebedStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val illegalNegative: Long,
    val pagesZero: Long,
    val soakedThin: Long,
    val soakedOk: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: GluebedStats = GluebedStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events, "ready" to ready,
        "degraded" to degraded, "empty" to empty,
        "failed" to failed, "illegalNegative" to illegalNegative,
        "pagesZero" to pagesZero, "soakedThin" to soakedThin,
        "soakedOk" to soakedOk,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class GluebedStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var illegalNegative = 0L
    private var pagesZero = 0L
    private var soakedThin = 0L
    private var soakedOk = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次欠胶降级。 */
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

    /** 登记一次负数入参。 */
    fun recordIllegalNegative() {
        illegalNegative++
    }

    /** 登记一次页数为零。 */
    fun recordPagesZero() {
        pagesZero++
    }

    /** 登记一次厚度欠浸。 */
    fun recordSoakedThin() {
        soakedThin++
    }

    /** 登记一次厚度达标。 */
    fun recordSoakedOk() {
        soakedOk++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GluebedStats = GluebedStats(
        events, ready, degraded, empty, failed,
        illegalNegative, pagesZero, soakedThin, soakedOk,
    )
}
