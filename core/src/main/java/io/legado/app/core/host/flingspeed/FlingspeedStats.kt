package io.legado.app.core.host.flingspeed

/**
 * 速度估算宿主只读累计统计（计数不参与状态判定）。
 *
 * 口径：
 * - eventTotal：进入状态机的事件总数；
 * - rejectedCount：耗时非法 / 位移溢出被拒的次数；
 * - clampedCount：衰减系数或初速度越界被钳制的次数；
 * - degradedCount：落 Degraded 的次数（钳制或不收敛封顶）；
 * - measureCount：完成有效采集估算的次数。
 */
data class FlingspeedStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
    val measureCount: Int = 0,
) {

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
        "measureCount" to measureCount,
    )

    companion object {
        /** 空基线：五项计数全部归零。 */
        val Empty: FlingspeedStats = FlingspeedStats()
    }
}
