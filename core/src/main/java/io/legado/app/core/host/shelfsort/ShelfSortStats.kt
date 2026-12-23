package io.legado.app.core.host.shelfsort

/**
 * 排序状态机只读累计统计：事件总数、被拒数、非法数、钳制数、降级数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 非法引用事件数
 * @param clamped 进度越界被钳制的记录数
 * @param degraded 进入降级态（有缺失字段）的次数
 */
data class ShelfSortStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: ShelfSortStats = ShelfSortStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "degraded" to degraded.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 */
class ShelfSortStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var degraded = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法引用。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次进度钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次进入降级态。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ShelfSortStats = ShelfSortStats(events, rejected, invalid, clamped, degraded)
}
