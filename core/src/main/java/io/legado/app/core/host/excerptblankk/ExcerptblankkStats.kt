package io.legado.app.core.host.excerptblankk

/**
 * 摘录空态只读累计统计：事件总数、有效放行、超长降级、空态装配、超长无句次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 摘录有效、未进空态的次数。
 * @property degraded 超长且无有效句、降级建议的次数。
 * @property empty 为空或全空白、装配空态文案的次数。
 * @property oversized 触发超长无句场景的次数。
 */
data class ExcerptblankkStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val oversized: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: ExcerptblankkStats = ExcerptblankkStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "oversized" to oversized,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ExcerptblankkStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var oversized = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次有效放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次超长降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空态装配。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次超长无句场景。 */
    fun recordOversized() {
        oversized++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ExcerptblankkStats =
        ExcerptblankkStats(events, ready, degraded, empty, oversized)
}
