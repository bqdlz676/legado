package io.legado.app.core.host.ringarc

/**
 * 圆弧统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；成功数 = 被接受并改了状态的事件；
 * 非法数 = 非法输入被拒；钳制数 = 进度越界被夹紧；退化半径数 = 半径非正落 Empty 的次数；
 * 整圆数 = 进度达到满值、扫满 360° 的次数。本包无逐出支路。
 */
data class RingarcStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val emptyRadiusCount: Int = 0,
    val fullCircleCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "emptyRadiusCount" to emptyRadiusCount,
        "fullCircleCount" to fullCircleCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RingarcStats = RingarcStats()
    }
}
