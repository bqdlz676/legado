package io.legado.app.core.host.inkfuse

/**
 * 叠墨合并统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount 本包无非法参数支路，恒为 0；
 * droppedCount = 被同层重叠笔吸收丢弃的笔画数；keptCount = 保留笔画数；
 * layerCount = 出现过的层号数；rejectedCount = 点列为空被剔除的笔画数。
 */
data class InkfuseStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val droppedCount: Int = 0,
    val keptCount: Int = 0,
    val layerCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "droppedCount" to droppedCount,
        "keptCount" to keptCount,
        "layerCount" to layerCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: InkfuseStats = InkfuseStats()
    }
}
