package io.legado.app.core.host.pageturneffect

/**
 * 翻页效果统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的事件（未开始拖拽即 Drag / EndDrag 等）；
 * - invalidCount：入参非法（NaN / 无穷）落 Failed 的次数；
 * - clampedCount：ratio / 动画时长越界被钳制的次数；
 * - degradedCount：CURL 因非横屏回落到 SLIDE 的次数。
 *
 * 同批另外两包（notepanel / bookshelfedit）各自取自己的统计子集，键名稳定，供后续接线观测打点。
 */
data class PageTurnEffectStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PageTurnEffectStats = PageTurnEffectStats()
    }
}
