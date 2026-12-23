package io.legado.app.core.host.driftvec

/**
 * 矢量漂移统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一条事件；
 * - tiltCount = 已处理的倾角采样条数；
 * - readyCount / degradedCount / emptyCount / failedCount = 落入四态的采样条数；
 * - boundaryHits = 触及任一单轴边界的采样次数；
 * - peakAbsDx / peakAbsDy = 历史单轴位移绝对值峰值。
 */
data class DriftvecStats(
    val eventTotal: Int = 0,
    val tiltCount: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val boundaryHits: Int = 0,
    val peakAbsDx: Int = 0,
    val peakAbsDy: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "tiltCount" to tiltCount,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "boundaryHits" to boundaryHits,
        "peakAbsDx" to peakAbsDx,
        "peakAbsDy" to peakAbsDy,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DriftvecStats = DriftvecStats()
    }
}
