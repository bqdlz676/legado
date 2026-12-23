package io.legado.app.core.host.magnolblank

/**
 * 玉兰纹空态分诊统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 单空态次数；degradedCount = 双空次数；readyCount = 非空次数；
 * petalZeroCount = 瓣数为零次数；flowerZeroCount = 花数为零次数；
 * diameterInvalidCount = 花径非法次数；doubleBlankCount = 瓣数花数双空次数。
 */
data class MagnolblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val petalZeroCount: Int = 0,
    val flowerZeroCount: Int = 0,
    val diameterInvalidCount: Int = 0,
    val doubleBlankCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "petalZeroCount" to petalZeroCount,
        "flowerZeroCount" to flowerZeroCount,
        "diameterInvalidCount" to diameterInvalidCount,
        "doubleBlankCount" to doubleBlankCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MagnolblankStats = MagnolblankStats()
    }
}
