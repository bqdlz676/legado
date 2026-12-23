package io.legado.app.core.host.layertoggle

/**
 * 图层开关统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；被拒数 = 超上限拒开；隐式关闭数 = 互斥对
 * 先开者被压下的次数；钳制数 = 档位越界钳制；非法数 = 落点非法；切换成功数 = 被Host
 * 接受并改了状态的开关 / 调档 / 聚焦事件。空序列记 [Empty]，不除零。
 */
data class LayerToggleStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val implicitOffCount: Int = 0,
    val clampedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "implicitOffCount" to implicitOffCount,
        "clampedCount" to clampedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LayerToggleStats = LayerToggleStats()
    }
}
