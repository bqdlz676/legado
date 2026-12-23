package io.legado.app.core.host.inkpaletteflow

/**
 * 墨色盘统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 墨色名解析失败回落 INK；钳制数 = 底色亮度越界被钳回；
 * 逐出数 = recent 超上限丢掉的尾部条目；低对比数 = 触发低对比提示的次数；
 * 成功数 = 被接受并改了状态的事件。本包无去重支路，对应字段不设。
 */
data class InkPaletteFlowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val evictedCount: Int = 0,
    val lowContrastCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "evictedCount" to evictedCount,
        "lowContrastCount" to lowContrastCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkPaletteFlowStats = InkPaletteFlowStats()
    }
}
