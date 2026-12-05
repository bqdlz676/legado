package io.legado.app.core.host.tapzone

/**
 * 触控分区统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 无尺寸 / 无挂起可消费等被拒收次数；
 * 非法数 = 非法配置次数；钳制数本包语义恒为 0，保留字段位对齐三包统计契约；
 * 双击数 = 300ms 窗口内同区二次命中（含外部显式 DoubleTap 消费挂起）；
 * 边界数 = 落点压线归 CENTER 的次数；菜单数 = 中栏呼出次数；
 * 兜底数本包恒为 0，保留字段位。
 */
data class TapZoneStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val doubledCount: Int = 0,
    val borderCount: Int = 0,
    val centerTapCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "doubledCount" to doubledCount,
        "borderCount" to borderCount,
        "centerTapCount" to centerTapCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TapZoneStats = TapZoneStats()
    }
}
