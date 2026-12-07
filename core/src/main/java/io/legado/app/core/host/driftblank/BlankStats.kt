package io.legado.app.core.host.driftblank

/**
 * 空态分类统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一条事件；
 * - angleMissingCount / maxZeroCount / dampingIllegalCount = 三种已知空态命中次数；
 * - degradedCount = 附带降级明细的已知空态次数；failedCount = 未识别分类次数；
 * - lastTextKey = 最近一次出的文案键，空串表示尚未出文案。
 */
data class BlankStats(
    val eventTotal: Int = 0,
    val angleMissingCount: Int = 0,
    val maxZeroCount: Int = 0,
    val dampingIllegalCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val lastTextKey: String = "",
) {

    /** 只读快照：计数键名稳定，供后续接线观测打点；文案键另行读取 [lastTextKey]。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "angleMissingCount" to angleMissingCount,
        "maxZeroCount" to maxZeroCount,
        "dampingIllegalCount" to dampingIllegalCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BlankStats = BlankStats()
    }
}
