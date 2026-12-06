package io.legado.app.core.host.scrollbeat

/**
 * 滚动节奏统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的非静止 Tick 事件；拒数 = dtMs=0 速度未更新；钳制数 = 偏移
 * 越界被限位；越界数 = 拖过顶 / 底边界；停住数 = 到达边界立即清速度；沉降数 = 惯性衰减到
 * 阈值内自然停止。空序列记 [Empty]，不除零。
 */
data class ScrollBeatStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val overscrollCount: Int = 0,
    val stoppedCount: Int = 0,
    val settledCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "overscrollCount" to overscrollCount,
        "stoppedCount" to stoppedCount,
        "settledCount" to settledCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScrollBeatStats = ScrollBeatStats()
    }
}
