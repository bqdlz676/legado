package io.legado.app.core.host.sourcehealth

/**
 * 健康度宿主只读累计统计：事件总数、被拒数、非法条目数、降级次数、失效条目数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 标识空白或次数为负的非法条目数
 * @param degraded 进入降级态的次数
 * @param broken 等级为 Broken 的条目计数
 */
data class SourcehealthStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val degraded: Long,
    val broken: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SourcehealthStats = SourcehealthStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "degraded" to degraded.toInt(),
        "broken" to broken.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 */
class SourcehealthStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var degraded = 0L
    private var broken = 0L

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

    /** 登记一次进入降级态。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次失效条目。 */
    fun recordBroken() {
        broken++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SourcehealthStats = SourcehealthStats(events, rejected, invalid, degraded, broken)
}
