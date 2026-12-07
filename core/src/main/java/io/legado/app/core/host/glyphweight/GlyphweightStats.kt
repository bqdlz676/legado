package io.legado.app.core.host.glyphweight

/**
 * 字重换算统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 换算批次 = 产出有效结论、未进 Failed 的查询次数；
 * - 降级批次 = 换算结果发生钳位的查询次数；
 * - 失败批次 = 基准值非法的查询次数；
 * - 钳位次数 = 笔画或字距被边界收住的要素个数（一次查询最多计 2）。
 */
data class GlyphweightStats(
    val eventTotal: Int = 0,
    val applyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val clampCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "applyCount" to applyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "clampCount" to clampCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GlyphweightStats = GlyphweightStats()
    }
}
