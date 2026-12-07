package io.legado.app.core.host.excerpttag

/**
 * 标签建议只读累计统计：事件总数、命中放行、零命中兜底、空文本、给出过
 * 命中标签的次数、退回通用标签的次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 有命中关键词、给出定制标签的次数。
 * @property degraded 零命中、退回通用标签的次数。
 * @property empty 摘录文本为空白的次数。
 * @property tagged 至少产出一个命中标签的次数。
 * @property fallback 触发通用兜底标签的次数。
 */
data class ExcerpttagStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val tagged: Long,
    val fallback: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: ExcerpttagStats = ExcerpttagStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "tagged" to tagged,
        "fallback" to fallback,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ExcerpttagStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var tagged = 0L
    private var fallback = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次命中放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次零命中兜底。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空文本。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次命中标签产出。 */
    fun recordTagged() {
        tagged++
    }

    /** 登记一次通用兜底触发。 */
    fun recordFallback() {
        fallback++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ExcerpttagStats =
        ExcerpttagStats(events, ready, degraded, empty, tagged, fallback)
}
