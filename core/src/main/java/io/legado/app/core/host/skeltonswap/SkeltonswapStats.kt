package io.legado.app.core.host.skeltonswap

/**
 * 过渡只读累计统计：事件总数、被拒数、达到阈值次数、占比越界次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（不可解析文本、非法阈值等）
 * @param swaps 占比达到阈值、应撤骨架的次数
 * @param degraded 上报占比越界并被钳制的次数
 */
data class SkeltonswapStats(
    val events: Long,
    val rejected: Long,
    val swaps: Long,
    val degraded: Long,
) {

    companion object {

        /** 空基线：四项计数全部归零。 */
        val Empty: SkeltonswapStats = SkeltonswapStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "swaps" to swaps.toInt(),
        "degraded" to degraded.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SkeltonswapStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var swaps = 0L
    private var degraded = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次达到阈值。 */
    fun recordSwap() {
        swaps++
    }

    /** 登记一次占比越界。 */
    fun recordDegraded() {
        degraded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SkeltonswapStats =
        SkeltonswapStats(events, rejected, swaps, degraded)
}
