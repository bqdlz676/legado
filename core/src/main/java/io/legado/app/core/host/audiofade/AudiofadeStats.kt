package io.legado.app.core.host.audiofade

/**
 * 淡入淡出统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 包络参数非法次数；
 * clampedCount = 取样时刻越界被夹紧次数；rampCount = 落在渐变段次数；
 * holdCount = 落在保持段次数；placeholderCount 本包恒为 0，保留字段位对齐契约。
 */
data class AudiofadeStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val rampCount: Int = 0,
    val holdCount: Int = 0,
    val placeholderCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "rampCount" to rampCount,
        "holdCount" to holdCount,
        "placeholderCount" to placeholderCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AudiofadeStats = AudiofadeStats()
    }
}
