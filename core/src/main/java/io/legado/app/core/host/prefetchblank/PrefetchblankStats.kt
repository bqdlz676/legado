package io.legado.app.core.host.prefetchblank

/**
 * 预取空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - shown = 空态展示次数；
 * - custom = 走自定义建议的次数；
 * - fallback = 自定义失效、回退内置建议的次数；
 * - invalid = 上下文被判定非法的次数。
 */
data class PrefetchblankStats(
    val shown: Int = 0,
    val custom: Int = 0,
    val fallback: Int = 0,
    val invalid: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "shown" to shown,
        "custom" to custom,
        "fallback" to fallback,
        "invalid" to invalid,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PrefetchblankStats = PrefetchblankStats()
    }
}
