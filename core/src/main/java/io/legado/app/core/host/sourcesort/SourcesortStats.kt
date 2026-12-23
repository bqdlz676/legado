package io.legado.app.core.host.sourcesort

/**
 * 排序宿主只读累计统计：事件总数、被拒数、非法条目数、越界钳制数、缺失条数、降级次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 标识空白的非法条目数
 * @param clamped 可用性越界被钳制的条目数
 * @param missing 耗时缺失（负数）的条目数
 * @param degraded 进入降级态的次数
 */
data class SourcesortStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val missing: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SourcesortStats = SourcesortStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "missing" to missing.toInt(),
        "degraded" to degraded.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 */
class SourcesortStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var missing = 0L
    private var degraded = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法条目。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次越界钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次耗时缺失。 */
    fun recordMissing() {
        missing++
    }

    /** 登记一次进入降级态。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SourcesortStats = SourcesortStats(events, rejected, invalid, clamped, missing, degraded)
}
