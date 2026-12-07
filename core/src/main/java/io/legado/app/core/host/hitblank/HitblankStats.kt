package io.legado.app.core.host.hitblank

/**
 * 搜索空态装配只读累计统计：事件总数、被拒数、三场景计数、弱化引导次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（未知场景码等）
 * @param byEmptyKeyword 关键词为空场景装配次数
 * @param byEmptyText 正文为空场景装配次数
 * @param byNoMatch 无命中场景装配次数
 * @param degraded 长词无命中落弱化引导的次数
 */
data class HitblankStats(
    val events: Long,
    val rejected: Long,
    val byEmptyKeyword: Long,
    val byEmptyText: Long,
    val byNoMatch: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: HitblankStats = HitblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "byEmptyKeyword" to byEmptyKeyword.toInt(),
        "byEmptyText" to byEmptyText.toInt(),
        "byNoMatch" to byNoMatch.toInt(),
        "degraded" to degraded.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class HitblankStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var byEmptyKeyword = 0L
    private var byEmptyText = 0L
    private var byNoMatch = 0L
    private var degraded = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次关键词为空场景装配。 */
    fun recordEmptyKeyword() {
        byEmptyKeyword++
    }

    /** 登记一次正文为空场景装配。 */
    fun recordEmptyText() {
        byEmptyText++
    }

    /** 登记一次无命中场景装配。 */
    fun recordNoMatch() {
        byNoMatch++
    }

    /** 登记一次弱化引导。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HitblankStats =
        HitblankStats(events, rejected, byEmptyKeyword, byEmptyText, byNoMatch, degraded)
}
