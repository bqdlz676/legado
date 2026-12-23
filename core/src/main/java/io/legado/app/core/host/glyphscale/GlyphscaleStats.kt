package io.legado.app.core.host.glyphscale

/**
 * 缩放链统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 缩放批次 = 产出有效结论、未进 Failed 的查询次数；
 * - 降级批次 = 下探过字号或钳位过基准字号的查询次数；
 * - 失败批次 = 输入非法或最小字号仍溢出的查询次数；
 * - 钳位次数 = 基准字号被边界收住的查询次数。
 */
data class GlyphscaleStats(
    val eventTotal: Int = 0,
    val scaledCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val clampCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "scaledCount" to scaledCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "clampCount" to clampCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GlyphscaleStats = GlyphscaleStats()
    }
}
