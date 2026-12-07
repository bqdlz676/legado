package io.legado.app.core.host.flingedge

/**
 * 边界判定宿主只读累计统计（计数不参与状态判定）。
 *
 * 口径：
 * - eventTotal：进入状态机的事件总数；
 * - rejectedCount：尺寸 / 偏移 / 速度非法被拒的次数；
 * - edgeHitCount：命中触顶 / 触底或存在越界回弹的次数；
 * - degradedCount：落 Degraded 的次数（不足一屏或越界回弹）；
 * - assessCount：完成有效判定的次数。
 */
data class FlingedgeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val edgeHitCount: Int = 0,
    val degradedCount: Int = 0,
    val assessCount: Int = 0,
) {

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "edgeHitCount" to edgeHitCount,
        "degradedCount" to degradedCount,
        "assessCount" to assessCount,
    )

    companion object {
        /** 空基线：五项计数全部归零。 */
        val Empty: FlingedgeStats = FlingedgeStats()
    }
}
