package io.legado.app.core.host.brushshaftform

/**
 * 笔杆形制累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 形制正常次数；emptyCount = 杆长或杆径为零次数；
 * degradedCount = 越界次数；failedCount = 非法入参次数；zeroShaftCount = 杆长为零次数；
 * zeroDiameterCount = 杆径为零次数；outOfRangeCount = 三项任一越界次数；invalidCount = 负值或 NaN 次数。
 */
data class BrushshaftformStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val zeroShaftCount: Int = 0,
    val zeroDiameterCount: Int = 0,
    val outOfRangeCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "zeroShaftCount" to zeroShaftCount,
        "zeroDiameterCount" to zeroDiameterCount,
        "outOfRangeCount" to outOfRangeCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BrushshaftformStats = BrushshaftformStats()
    }
}
