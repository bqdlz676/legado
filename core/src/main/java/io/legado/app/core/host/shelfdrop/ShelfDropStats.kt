package io.legado.app.core.host.shelfdrop

/**
 * 下拉浮层状态机只读累计统计：事件总数、被拒数、非法数、钳制数、降级数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 触达多选上限被拒的次数
 * @param invalid 命中禁用 / 不存在条目的次数
 * @param clamped 字段钳制次数（浮层包恒为 0，预留同口径字段）
 * @param degraded 进入降级态次数（浮层包预留，当前恒为 0）
 */
data class ShelfDropStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: ShelfDropStats = ShelfDropStats(0, 0, 0, 0, 0)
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
class ShelfDropStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var degraded = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次触达上限被拒。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法 / 禁用引用。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次字段钳制（浮层包预留，当前不调用）。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次进入降级态（浮层包预留，当前不调用）。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ShelfDropStats = ShelfDropStats(events, rejected, invalid, clamped, degraded)
}
