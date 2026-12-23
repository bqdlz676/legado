package io.legado.app.core.host.inkdropshadow

/**
 * 墨滴投影统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 衰减量非正 / Failed 挡回；
 * 非法数 = 输入含非有限浮点；钳制数 = 落点坐标或半径越界被钳回；
 * 消散数 = 投影超上限挤散最早一滴；清空数 = 浓度归 0 清空投影清单；
 * 成功数 = 被接受并改了状态的事件。
 */
data class InkdropshadowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val displacedCount: Int = 0,
    val clearedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "displacedCount" to displacedCount,
        "clearedCount" to clearedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkdropshadowStats = InkdropshadowStats()
    }
}
