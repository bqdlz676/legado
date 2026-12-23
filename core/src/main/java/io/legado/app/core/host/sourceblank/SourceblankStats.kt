package io.legado.app.core.host.sourceblank

/**
 * 空态宿主只读累计统计：事件总数、自定义建议次数、回退内置次数、非法条目数、降级次数。
 *
 * @param events 进入状态机的事件总数
 * @param custom 采用自定义建议的次数
 * @param fallback 自定义建议全空、回退内置的次数
 * @param invalid 标识空白的非法条目数
 * @param degraded 进入停用空态的次数
 */
data class SourceblankStats(
    val events: Long,
    val custom: Long,
    val fallback: Long,
    val invalid: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SourceblankStats = SourceblankStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "custom" to custom.toInt(),
        "fallback" to fallback.toInt(),
        "invalid" to invalid.toInt(),
        "degraded" to degraded.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外。 */
class SourceblankStatsRecorder {

    private var events = 0L
    private var custom = 0L
    private var fallback = 0L
    private var invalid = 0L
    private var degraded = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次采用自定义建议。 */
    fun recordCustom() {
        custom++
    }

    /** 登记一次回退内置建议。 */
    fun recordFallback() {
        fallback++
    }

    /** 登记一次非法条目。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次进入停用空态。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SourceblankStats = SourceblankStats(events, custom, fallback, invalid, degraded)
}
