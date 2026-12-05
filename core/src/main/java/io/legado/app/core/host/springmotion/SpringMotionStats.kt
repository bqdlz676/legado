package io.legado.app.core.host.springmotion

/**
 * 弹簧动效统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = dtMs ≤0、目标非有限等被拒绝不积分的事件；
 * - 钳制数 = 弹簧参数越界被双向钳制的次数（判据②）；
 * - 收口数 = 积分帧达到 settled 容差并归位的次数（判据④）；
 * - 重定向数 = 运动中途 [SpringMotionEvent.To] 改目标的次数（判据⑤）。
 * 本包无丢弃 / 回落支路，对应字段不设。
 */
data class SpringMotionStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val settledCount: Int = 0,
    val retargetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "settledCount" to settledCount,
        "retargetCount" to retargetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SpringMotionStats = SpringMotionStats()
    }
}
