package io.legado.app.core.host.gildedglow

/**
 * 暖金辉光统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 模式名解析失败；钳制数 = 规格分量越界被钳回；
 * 忽略数 = NONE 模式下触发不生效；防抖数 = 同时刻 / 更早重复触发被保留原时间戳；
 * 衰减完数 = 线性衰减到 0 并清 atMs；单调守护数 = 回拨时间戳被拦、强度未回升；
 * 成功数 = 被接受并改了状态的事件。
 */
data class GildedGlowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val ignoredCount: Int = 0,
    val debouncedCount: Int = 0,
    val fadedCount: Int = 0,
    val monotonicCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "ignoredCount" to ignoredCount,
        "debouncedCount" to debouncedCount,
        "fadedCount" to fadedCount,
        "monotonicCount" to monotonicCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GildedGlowStats = GildedGlowStats()
    }
}
