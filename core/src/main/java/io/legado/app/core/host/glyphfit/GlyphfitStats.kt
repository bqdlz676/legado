package io.legado.app.core.host.glyphfit

/**
 * 装字适配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 成功批次 = 整行或部分装出有效结论、未进 Failed 的查询；
 * - 降级批次 = 部分装下或折算过缩减字号的查询次数；
 * - 失败批次 = 预算 / 字号非法或最小字号仍溢出的查询次数；
 * - 空批次 = 码位序列为空的查询次数；
 * - 生僻字数 = 被识别为生僻档的码位个数，供观测台账核对。
 */
data class GlyphfitStats(
    val eventTotal: Int = 0,
    val packedBatches: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val emptyCount: Int = 0,
    val rareGlyphs: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "packedBatches" to packedBatches,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "emptyCount" to emptyCount,
        "rareGlyphs" to rareGlyphs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GlyphfitStats = GlyphfitStats()
    }
}
