package io.legado.app.core.host.discoverfeed

/**
 * 发现页卡流统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐派单 §5 统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 翻页条件不满足被拦；去重数 = 同 id 合并；
 * 换位数 = 同类超限与异类卡换位；截断数 = 超高度预算被截到下一页的卡。
 * 本包无钳制 / 非法支路，对应字段不设。
 */
data class DiscoverFeedStats(
    val events: Int = 0,
    val rejected: Int = 0,
    val deduped: Int = 0,
    val reordered: Int = 0,
    val clipped: Int = 0,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: DiscoverFeedStats = DiscoverFeedStats()
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events,
        "rejected" to rejected,
        "deduped" to deduped,
        "reordered" to reordered,
        "clipped" to clipped,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DiscoverFeedStatsRecorder {

    private var events = 0
    private var rejected = 0
    private var deduped = 0
    private var reordered = 0
    private var clipped = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次翻页被条件拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一条同 id 被合并。 */
    fun recordDeduped() {
        deduped++
    }

    /** 登记一次同类换位。 */
    fun recordReordered() {
        reordered++
    }

    /** 登记一张超预算截断到下一页的卡。 */
    fun recordClipped() {
        clipped++
    }

    /** 取当前计数只读快照；冻结一份副本对外，避免观测层顺手改掉内部累计值。 */
    fun snapshot(): DiscoverFeedStats =
        DiscoverFeedStats(events, rejected, deduped, reordered, clipped)
}
