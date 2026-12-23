package io.legado.app.core.host.excerpttrim

/**
 * 摘录清洗只读累计统计：事件总数、放行、重修降级、空摘录、发生过改动的次数、
 * 省略号被统一的次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 清洗后正常放行的次数。
 * @property degraded 改动偏重（达到降级阈值）的次数。
 * @property empty 原始或清洗后为空的次数。
 * @property repaired 至少修正一处的次数。
 * @property ellipsisFixed 省略号被统一为规范写法的次数。
 */
data class ExcerpttrimStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val repaired: Long,
    val ellipsisFixed: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: ExcerpttrimStats = ExcerpttrimStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "repaired" to repaired,
        "ellipsisFixed" to ellipsisFixed,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ExcerpttrimStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var repaired = 0L
    private var ellipsisFixed = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次重修降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空摘录。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次发生过改动的清洗。 */
    fun recordRepaired() {
        repaired++
    }

    /** 登记一次省略号统一。 */
    fun recordEllipsisFixed() {
        ellipsisFixed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ExcerpttrimStats =
        ExcerpttrimStats(events, ready, degraded, empty, repaired, ellipsisFixed)
}
