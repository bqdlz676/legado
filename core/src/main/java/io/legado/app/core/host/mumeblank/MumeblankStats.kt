package io.legado.app.core.host.mumeblank

/**
 * 梅纹空态兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；readyCount = 非空态正常次数；
 * emptyCount = 空表次数；singleCount = 单瓣次数；monoCount = 全同色次数；nanCount = 坐标全 NaN 次数；
 * denseCount = 极密次数；sparseCount = 极疏次数。
 */
data class MumeblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val singleCount: Int = 0,
    val monoCount: Int = 0,
    val nanCount: Int = 0,
    val denseCount: Int = 0,
    val sparseCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "singleCount" to singleCount,
        "monoCount" to monoCount,
        "nanCount" to nanCount,
        "denseCount" to denseCount,
        "sparseCount" to sparseCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MumeblankStats = MumeblankStats()
    }
}
