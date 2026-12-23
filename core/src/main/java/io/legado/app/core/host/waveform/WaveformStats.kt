package io.legado.app.core.host.waveform

/**
 * 波形整形统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；transformCount = 完成的整形次数；
 * clampedCount = 进度越界被夹紧次数；endpointCount = 落在 0/1 端点次数；
 * invalidCount = 参数非法次数；placeholderCount 本包恒为 0，保留字段位对齐契约。
 */
data class WaveformStats(
    val eventTotal: Int = 0,
    val transformCount: Int = 0,
    val clampedCount: Int = 0,
    val endpointCount: Int = 0,
    val invalidCount: Int = 0,
    val placeholderCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "transformCount" to transformCount,
        "clampedCount" to clampedCount,
        "endpointCount" to endpointCount,
        "invalidCount" to invalidCount,
        "placeholderCount" to placeholderCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WaveformStats = WaveformStats()
    }
}
