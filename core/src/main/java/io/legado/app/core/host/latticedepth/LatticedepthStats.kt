package io.legado.app.core.host.latticedepth

/**
 * 压深测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；pressCount = 已处理的压深条数；
 * throughCount = 判压穿落 Degraded 的次数；emptyCount = 压深为 0 落 Empty 的次数；
 * failedCount = 非法输入落 Failed 的次数。
 */
data class LatticedepthStats(
    val eventTotal: Int = 0,
    val pressCount: Int = 0,
    val throughCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "pressCount" to pressCount,
        "throughCount" to throughCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LatticedepthStats = LatticedepthStats()
    }
}
