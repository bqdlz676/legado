package io.legado.app.core.host.hitspan

/**
 * 命中区间扫描只读累计统计：事件总数、被拒数、扫描次数、命中总数、保留条数、截断次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（空正文 / 空关键词 / 关键词过长）
 * @param scanned 完成一轮正文扫描的次数
 * @param matches 钳位前累计命中总数
 * @param kept 累计实际保留条数
 * @param truncated 命中超出上限被截断的扫描轮次
 */
data class HitspanStats(
    val events: Long,
    val rejected: Long,
    val scanned: Long,
    val matches: Long,
    val kept: Long,
    val truncated: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: HitspanStats = HitspanStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "scanned" to scanned.toInt(),
        "matches" to matches.toInt(),
        "kept" to kept.toInt(),
        "truncated" to truncated.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class HitspanStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var scanned = 0L
    private var matches = 0L
    private var kept = 0L
    private var truncated = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一轮完成的正文扫描。 */
    fun recordScanned() {
        scanned++
    }

    /** 累加本轮命中总数。 */
    fun recordMatches(count: Int) {
        matches += count
    }

    /** 累加本轮实际保留条数。 */
    fun recordKept(count: Int) {
        kept += count
    }

    /** 登记一轮命中被截断。 */
    fun recordTruncated() {
        truncated++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HitspanStats =
        HitspanStats(events, rejected, scanned, matches, kept, truncated)
}
