package io.legado.app.core.host.cpcbase

/**
 * 根据地多边形度量统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 两轴不等长 / 顶点不足 /
 * 千分比越界被记非法的次数；emptyCount = 空轮廓落 Empty 的次数；degenerateCount =
 * 退化多边形（包围盒零边或面积为零）次数；pointTotal = 累计纳入度量的顶点数；
 * areaTotal = 累计近似面积（Long 口径累计）；placeholderCount 本包恒为 0。
 */
data class CpcbaseStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degenerateCount: Int = 0,
    val pointTotal: Int = 0,
    val areaTotal: Long = 0L,
    val placeholderCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。Long 计数一并展开为整数键。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "eventTotal" to eventTotal.toLong(),
        "invalidCount" to invalidCount.toLong(),
        "emptyCount" to emptyCount.toLong(),
        "degenerateCount" to degenerateCount.toLong(),
        "pointTotal" to pointTotal.toLong(),
        "areaTotal" to areaTotal,
        "placeholderCount" to placeholderCount.toLong(),
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CpcbaseStats = CpcbaseStats()
    }
}
