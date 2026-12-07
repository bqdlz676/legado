package io.legado.app.core.host.insertsheet

/**
 * 夹页定位只读累计统计：事件总数、放行、越界夹紧降级、无夹页、非法几何、
 * 越封皮次数、夹紧次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 索引落在夹页范围内、正常定位的次数。
 * @property degraded 索引越界、夹紧后继续定位的次数。
 * @property empty 夹页数非正的次数。
 * @property failed 几何量为负的次数。
 * @property beyondCover 夹页探出越过封皮外沿的次数。
 * @property clamped 发生过索引夹紧的次数。
 */
data class InsertsheetStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val beyondCover: Long,
    val clamped: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: InsertsheetStats = InsertsheetStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "beyondCover" to beyondCover,
        "clamped" to clamped,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class InsertsheetStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var beyondCover = 0L
    private var clamped = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次越界降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次无夹页。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法几何。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次越封皮。 */
    fun recordBeyondCover() {
        beyondCover++
    }

    /** 登记一次索引夹紧。 */
    fun recordClamped() {
        clamped++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): InsertsheetStats =
        InsertsheetStats(events, ready, degraded, empty, failed, beyondCover, clamped)
}
