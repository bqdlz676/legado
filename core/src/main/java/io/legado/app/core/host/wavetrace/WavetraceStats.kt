package io.legado.app.core.host.wavetrace

/**
 * 翻页轨迹采样统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；sampleCount = 完成的取样次数；
 * clampedCount = 比例越界被夹紧次数；endpointCount = 落在起止端次数；
 * invalidCount = 参数非法次数；placeholderCount 本包恒为 0，保留字段位对齐契约。
 */
data class WavetraceStats(
    val eventTotal: Int = 0,
    val sampleCount: Int = 0,
    val clampedCount: Int = 0,
    val endpointCount: Int = 0,
    val invalidCount: Int = 0,
    val placeholderCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "sampleCount" to sampleCount,
        "clampedCount" to clampedCount,
        "endpointCount" to endpointCount,
        "invalidCount" to invalidCount,
        "placeholderCount" to placeholderCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WavetraceStats = WavetraceStats()
    }
}
