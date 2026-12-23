package io.legado.app.core.host.latticecell

/**
 * 分格统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；planCount = 已处理的规划条数；
 * symmetricCount = 余边对称落 Ready 的次数；asymmetricCount = 余边为奇落 Degraded 的次数；
 * emptyCount = 菱边为 0 落 Empty 的次数；failedCount = 版心非法落 Failed 的次数。
 */
data class LatticecellStats(
    val eventTotal: Int = 0,
    val planCount: Int = 0,
    val symmetricCount: Int = 0,
    val asymmetricCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "planCount" to planCount,
        "symmetricCount" to symmetricCount,
        "asymmetricCount" to asymmetricCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LatticecellStats = LatticecellStats()
    }
}
