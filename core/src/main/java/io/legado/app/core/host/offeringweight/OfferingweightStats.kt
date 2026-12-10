package io.legado.app.core.host.offeringweight

/**
 * 双权重排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rankedCount = 出报告批次次数；
 * invalidCount = 非法条目累计条数；schemeAUsed / schemeBUsed = 两套方案各被选用批次次数；
 * lastTopKSize = 最近一次报告前列条数。
 * 为什么方案分账：两套权重的排位差异是礼制注记要回看的口径，合并成一个“方案次数”会丢掉对照。
 */
data class OfferingweightStats(
    val eventTotal: Int = 0,
    val rankedCount: Int = 0,
    val invalidCount: Int = 0,
    val schemeAUsed: Int = 0,
    val schemeBUsed: Int = 0,
    val lastTopKSize: Int = 0,
    val emptyBatchCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rankedCount" to rankedCount,
        "invalidCount" to invalidCount,
        "schemeAUsed" to schemeAUsed,
        "schemeBUsed" to schemeBUsed,
        "lastTopKSize" to lastTopKSize,
        "emptyBatchCount" to emptyBatchCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OfferingweightStats = OfferingweightStats()
    }
}
