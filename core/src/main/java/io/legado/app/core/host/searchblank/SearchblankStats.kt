package io.legado.app.core.host.searchblank

/**
 * 空态装配状态机只读累计统计：事件总数、被拒数、三场景计数、重试次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（空闲态重试、未知场景码等）
 * @param byNoResult 无结果场景装配次数
 * @param byOffline 网络断开场景装配次数
 * @param byTimeout 等待超时场景装配次数
 * @param retries 重试发起次数
 */
data class SearchblankStats(
    val events: Long,
    val rejected: Long,
    val byNoResult: Long,
    val byOffline: Long,
    val byTimeout: Long,
    val retries: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SearchblankStats = SearchblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "byNoResult" to byNoResult.toInt(),
        "byOffline" to byOffline.toInt(),
        "byTimeout" to byTimeout.toInt(),
        "retries" to retries.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchblankStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var byNoResult = 0L
    private var byOffline = 0L
    private var byTimeout = 0L
    private var retries = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次无结果场景装配。 */
    fun recordNoResult() {
        byNoResult++
    }

    /** 登记一次网络断开场景装配。 */
    fun recordOffline() {
        byOffline++
    }

    /** 登记一次等待超时场景装配。 */
    fun recordTimeout() {
        byTimeout++
    }

    /** 登记一次重试发起。 */
    fun recordRetry() {
        retries++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchblankStats =
        SearchblankStats(events, rejected, byNoResult, byOffline, byTimeout, retries)
}
