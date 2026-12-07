package io.legado.app.core.host.inkosmanthus

/**
 * 辉光环序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 负环序 / 非法最大环数拒绝；
 * degradedCount = 环序超界走兜底亮度；queriedCount = 成功给出环序亮度的次数。
 * 空序列记 Empty，不除零。
 */
data class InkosmanthusStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val degradedCount: Int = 0,
    val queriedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "degradedCount" to degradedCount,
        "queriedCount" to queriedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkosmanthusStats = InkosmanthusStats()
    }
}
