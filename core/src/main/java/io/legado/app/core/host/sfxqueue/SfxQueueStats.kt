package io.legado.app.core.host.sfxqueue

/**
 * 音效队列统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐派单 §5 统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 静音期被压制的请求；丢弃数 = 队列超限逐出；
 * 节流数 = 120ms 内同类重复；截断数 = 播放超时被切；未知数 = 未登记种类被丢弃。
 * 本包无合并 / 钳制支路，对应字段不设。
 */
data class SfxQueueStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val droppedCount: Int = 0,
    val throttledCount: Int = 0,
    val clippedCount: Int = 0,
    val unknownCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "droppedCount" to droppedCount,
        "throttledCount" to throttledCount,
        "clippedCount" to clippedCount,
        "unknownCount" to unknownCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SfxQueueStats = SfxQueueStats()
    }
}
