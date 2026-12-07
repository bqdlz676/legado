package io.legado.app.core.host.scalefield

/**
 * 版心铺排统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * emptyCount = 鳞径或版心为零的空态次数；degradedCount = 鳞径过大次数；
 * staggerCount = 需要错位补缝的次数；rowTotal = 累计铺出的行数；
 * scaleTotal = 累计铺出的鳞片数。
 */
data class ScalefieldStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val staggerCount: Int = 0,
    val rowTotal: Int = 0,
    val scaleTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "staggerCount" to staggerCount,
        "rowTotal" to rowTotal,
        "scaleTotal" to scaleTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScalefieldStats = ScalefieldStats()
    }
}
