package io.legado.app.core.host.cpcsection

/**
 * 长征分段统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 序号越界 / 长度非法 / 可视长
 * 非法 / 节点数为负被记非法的次数；emptyCount = 无节点或全线长为零落 Empty 的次数；
 * crossedCount = 跨屏定位次数；splitTotal = 累计给出的分段点个数；nodeTotal = 累计
 * 纳入定位的节点数；deferredCount 本包无顺延支路，恒为 0。
 */
data class CpcsectionStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val crossedCount: Int = 0,
    val splitTotal: Int = 0,
    val nodeTotal: Int = 0,
    val deferredCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "crossedCount" to crossedCount,
        "splitTotal" to splitTotal,
        "nodeTotal" to nodeTotal,
        "deferredCount" to deferredCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CpcsectionStats = CpcsectionStats()
    }
}
