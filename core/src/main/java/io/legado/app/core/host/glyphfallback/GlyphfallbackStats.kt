package io.legado.app.core.host.glyphfallback

/**
 * 槽位回退统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 已注册槽位 = 当前库内非空档个数；
 * - 命中码位 = 裁决中被某档家族覆盖的码位个数；
 * - 缺字码位 = 未覆盖、进入 missing 列表的码位个数；
 * - 拒数 = 家族名为空等非法注册请求次数。
 */
data class GlyphfallbackStats(
    val eventTotal: Int = 0,
    val registeredSlots: Int = 0,
    val coveredCount: Int = 0,
    val missingCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "registeredSlots" to registeredSlots,
        "coveredCount" to coveredCount,
        "missingCount" to missingCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GlyphfallbackStats = GlyphfallbackStats()
    }
}
