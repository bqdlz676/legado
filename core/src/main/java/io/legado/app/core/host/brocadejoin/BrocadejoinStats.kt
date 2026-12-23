package io.legado.app.core.host.brocadejoin

/**
 * 锦地压印·接缝对齐统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法或脱开次数；
 * emptyCount = 双缝为空次数；degradedCount = 错缝次数；readyCount = 对齐次数；
 * mismatchSessionCount = 触发错缝提示次数；brokenCount = 接缝脱开次数。
 */
data class BrocadejoinStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val mismatchSessionCount: Int = 0,
    val brokenCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "mismatchSessionCount" to mismatchSessionCount,
        "brokenCount" to brokenCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BrocadejoinStats = BrocadejoinStats()
    }
}
