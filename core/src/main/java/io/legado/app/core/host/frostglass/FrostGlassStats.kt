package io.legado.app.core.host.frostglass

/**
 * 磨砂毛玻璃统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Failed 后被挡回的动作（空态可再携入覆盖）；
 * 非法数 = 非有限浮点等非法输入；覆盖数 = 自定义规格覆盖内置规格的次数；
 * 回落数 = 设备不支持模糊而回落通透态的次数；钳制数 = 规格字段被边界钳回的次数；
 * 降档数 = 低端机按模糊半径自动降一档的次数；缓存命中数 = 切回档位复用已缓存规格的次数；
 * 成功数 = 被接受并改了状态的事件。
 * 本包无去重 / 逐出支路，对应字段不设。
 */
data class FrostGlassStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val overriddenCount: Int = 0,
    val fallbackCount: Int = 0,
    val clampedCount: Int = 0,
    val autoDownCount: Int = 0,
    val cachedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "overriddenCount" to overriddenCount,
        "fallbackCount" to fallbackCount,
        "clampedCount" to clampedCount,
        "autoDownCount" to autoDownCount,
        "cachedCount" to cachedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FrostGlassStats = FrostGlassStats()
    }
}
