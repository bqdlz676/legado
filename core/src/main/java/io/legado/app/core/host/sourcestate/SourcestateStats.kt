package io.legado.app.core.host.sourcestate

/**
 * 状态机宿主只读累计统计：事件总数、被拒数、未解析标识数、累计变更数、批量操作次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 单条切换被规则拦截的次数
 * @param missing 批量切换中未解析的标识数
 * @param changed 实际发生状态变化的条目累计数
 * @param bulk 批量切换操作次数
 */
data class SourcestateStats(
    val events: Long,
    val rejected: Long,
    val missing: Long,
    val changed: Long,
    val bulk: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SourcestateStats = SourcestateStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "missing" to missing.toInt(),
        "changed" to changed.toInt(),
        "bulk" to bulk.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 */
class SourcestateStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var missing = 0L
    private var changed = 0L
    private var bulk = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一个未解析标识。 */
    fun recordMissing() {
        missing++
    }

    /** 登记一次状态变更。 */
    fun recordChanged() {
        changed++
    }

    /** 登记一次批量操作。 */
    fun recordBulk() {
        bulk++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SourcestateStats = SourcestateStats(events, rejected, missing, changed, bulk)
}
