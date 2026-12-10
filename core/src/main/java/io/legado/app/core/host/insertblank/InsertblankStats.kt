package io.legado.app.core.host.insertblank

/**
 * 夹页空态只读累计统计：事件总数、放行、薄书降级、空态、非法入参、
 * 无夹页次数、零书厚次数、非法索引次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 三种空态与薄书降级均未命中、排布正常的次数。
 * @property degraded 书厚低于最小可用厚度的次数。
 * @property empty 命中任一空态的次数。
 * @property failed 入参为负的次数。
 * @property noneCount 无夹页的细分计数。
 * @property thicknessZero 书厚为 0 的细分计数。
 * @property indexIllegal 索引越界的细分计数。
 */
data class InsertblankStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val noneCount: Long,
    val thicknessZero: Long,
    val indexIllegal: Long,
) {

    companion object {

        /** 空基线：八项计数全部归零。 */
        val Empty: InsertblankStats = InsertblankStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "ready" to ready.toInt(),
        "degraded" to degraded.toInt(),
        "empty" to empty.toInt(),
        "failed" to failed.toInt(),
        "noneCount" to noneCount.toInt(),
        "thicknessZero" to thicknessZero.toInt(),
        "indexIllegal" to indexIllegal.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class InsertblankStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var noneCount = 0L
    private var thicknessZero = 0L
    private var indexIllegal = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次薄书降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空态。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法入参。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次无夹页。 */
    fun recordNone() {
        noneCount++
    }

    /** 登记一次零书厚。 */
    fun recordThicknessZero() {
        thicknessZero++
    }

    /** 登记一次非法索引。 */
    fun recordIndexIllegal() {
        indexIllegal++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): InsertblankStats =
        InsertblankStats(events, ready, degraded, empty, failed, noneCount, thicknessZero, indexIllegal)
}
