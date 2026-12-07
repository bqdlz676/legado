package io.legado.app.core.host.latchweight

/**
 * 排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法批次次数；
 * emptyBatchCount = 空批次次数；readyCount = 成功排序次数；
 * rankedCount = 进入 TopK 条目的累计条数；
 * balancedCount / torqueFirstCount = 两套方案各自被选用的次数；
 * zeroScoreCount = 批次内总分归 0 的条目累计条数（片数与力矩归一皆为 0）。
 */
data class LatchweightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyBatchCount: Int = 0,
    val readyCount: Int = 0,
    val rankedCount: Int = 0,
    val balancedCount: Int = 0,
    val torqueFirstCount: Int = 0,
    val zeroScoreCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyBatchCount" to emptyBatchCount,
        "readyCount" to readyCount,
        "rankedCount" to rankedCount,
        "balancedCount" to balancedCount,
        "torqueFirstCount" to torqueFirstCount,
        "zeroScoreCount" to zeroScoreCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LatchweightStats = LatchweightStats()
    }
}
