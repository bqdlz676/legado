package io.legado.app.core.host.hapticplan

/**
 * 触感计划统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐派单 §5 统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；合并数 = 80ms 内同类重复；截断数 = 总时长 / pulse
 * 数超限被切尾部；钳制数 = 强度递减被钳到前值；未知数 = 未登记种类被丢弃。
 * 本包无拒数 / 丢弃 / 节流支路，对应字段不设。
 */
data class HapticPlanStats(
    val eventTotal: Int = 0,
    val mergedCount: Int = 0,
    val clippedCount: Int = 0,
    val clampedCount: Int = 0,
    val unknownCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "mergedCount" to mergedCount,
        "clippedCount" to clippedCount,
        "clampedCount" to clampedCount,
        "unknownCount" to unknownCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HapticPlanStats = HapticPlanStats()
    }
}
