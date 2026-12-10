package io.legado.app.core.host.azaleastep

/**
 * 杜鹃纹花期分期统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 拒收次数；nanCount = 进度非数次数；
 * readyCount = 正常落期次数；budCount / earlyCount / halfCount / fullCount / wiltCount = 各期落期次数。
 */
data class AzaleastepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val nanCount: Int = 0,
    val readyCount: Int = 0,
    val budCount: Int = 0,
    val earlyCount: Int = 0,
    val halfCount: Int = 0,
    val fullCount: Int = 0,
    val wiltCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "nanCount" to nanCount,
        "readyCount" to readyCount,
        "budCount" to budCount,
        "earlyCount" to earlyCount,
        "halfCount" to halfCount,
        "fullCount" to fullCount,
        "wiltCount" to wiltCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AzaleastepStats = AzaleastepStats()
    }
}
