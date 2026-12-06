package io.legado.app.core.host.fontfallback

/**
 * 字体回退统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 注销 / 裁决未知家族等找不到对象的动作；
 * - 缺字数 = 全链不覆盖、判 tofu 的裁决次数（判据②）；
 * - 环数 = 注册时检出循环引用并去重的次数（判据④）；
 * - 截断数 = 回退链超上限被截断的次数（判据③）。
 * 本包无跳过 / 封顶 / 丢弃支路，对应字段不设。
 */
data class FontFallbackStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val missCount: Int = 0,
    val cycleCount: Int = 0,
    val clampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "missCount" to missCount,
        "cycleCount" to cycleCount,
        "clampedCount" to clampedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontFallbackStats = FontFallbackStats()
    }
}
