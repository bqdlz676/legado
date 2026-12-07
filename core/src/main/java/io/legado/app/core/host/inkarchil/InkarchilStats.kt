package io.legado.app.core.host.inkarchil

/**
 * 纤维取样统计快照（只读累计，不参与状态判定）：eventTotal 事件总数；rejectedCount 坐标越界拒绝；
 * sampledCount 成功取样；trimmedCount 超容量裁最旧。空序列记 Empty，不除零。
 */
data class InkarchilStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val sampledCount: Int = 0,
    val trimmedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "sampledCount" to sampledCount,
        "trimmedCount" to trimmedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkarchilStats = InkarchilStats()
    }
}
