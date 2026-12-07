package io.legado.app.core.host.flingstop

/**
 * 停止帧表宿主只读累计统计（计数不参与状态判定）。
 *
 * 口径：
 * - eventTotal：进入状态机的事件总数；
 * - rejectedCount：初速度溢出被拒的次数；
 * - clampedCount：保留系数越界被钳制的次数；
 * - degradedCount：落 Degraded 的次数（钳制或停止帧出表）；
 * - planCount：完成帧表规划的次数。
 */
data class FlingstopStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
    val planCount: Int = 0,
) {

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
        "planCount" to planCount,
    )

    companion object {
        /** 空基线：五项计数全部归零。 */
        val Empty: FlingstopStats = FlingstopStats()
    }
}
