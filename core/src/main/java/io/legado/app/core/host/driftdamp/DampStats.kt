package io.legado.app.core.host.driftdamp

/**
 * 阻尼推进统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一条事件；
 * - dampCount = 已处理的帧推进条数；
 * - readyCount / degradedCount / emptyCount / failedCount = 落入四态的推进条数；
 * - stillCount = 推进后判静止的帧数；activeCount = 仍在收敛的帧数；
 * - peakResidual = 历史残余距离峰值；totalResidual = 残余距离累计和。
 */
data class DampStats(
    val eventTotal: Int = 0,
    val dampCount: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val stillCount: Int = 0,
    val activeCount: Int = 0,
    val peakResidual: Int = 0,
    val totalResidual: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "dampCount" to dampCount,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "stillCount" to stillCount,
        "activeCount" to activeCount,
        "peakResidual" to peakResidual,
        "totalResidual" to totalResidual,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DampStats = DampStats()
    }
}
