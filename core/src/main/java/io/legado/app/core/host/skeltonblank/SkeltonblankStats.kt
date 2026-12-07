package io.legado.app.core.host.skeltonblank

/**
 * 跳过判定只读累计统计：事件总数、被拒数、三跳过理由计数、跳过总次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（负耗时等）
 * @param byFast 极速加载跳过次数
 * @param byCache 缓存命中跳过次数
 * @param byOffline 离线读本地跳过次数
 * @param skipped 合计跳过骨架次数
 */
data class SkeltonblankStats(
    val events: Long,
    val rejected: Long,
    val byFast: Long,
    val byCache: Long,
    val byOffline: Long,
    val skipped: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SkeltonblankStats = SkeltonblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "byFast" to byFast.toInt(),
        "byCache" to byCache.toInt(),
        "byOffline" to byOffline.toInt(),
        "skipped" to skipped.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SkeltonblankStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var byFast = 0L
    private var byCache = 0L
    private var byOffline = 0L
    private var skipped = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次极速加载跳过。 */
    fun recordFast() {
        byFast++
    }

    /** 登记一次缓存命中跳过。 */
    fun recordCache() {
        byCache++
    }

    /** 登记一次离线跳过。 */
    fun recordOffline() {
        byOffline++
    }

    /** 登记一次合计跳过。 */
    fun recordSkipped() {
        skipped++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SkeltonblankStats =
        SkeltonblankStats(events, rejected, byFast, byCache, byOffline, skipped)
}
