package io.legado.app.core.host.omenchain

/**
 * 征应链统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 本包无拒收支路，恒 0；
 * invalidCount = ChainMissing 被记非法的次数；dedupedCount = 本包无跨链去重支路，恒 0；
 * unknownCount = 角色无法识别的环节数；missingCount = 缺段链节数；linkCount = 链节总数。
 */
data class OmenchainStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val unknownCount: Int = 0,
    val missingCount: Int = 0,
    val linkCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "unknownCount" to unknownCount,
        "missingCount" to missingCount,
        "linkCount" to linkCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OmenchainStats = OmenchainStats()
    }
}
