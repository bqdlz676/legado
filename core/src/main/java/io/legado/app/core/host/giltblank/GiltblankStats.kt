package io.legado.app.core.host.giltblank

/**
 * 刷金空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一次 diagnose；就绪数 = 进入 Ready；
 * 降级数 = 进入 Degraded；空态数 = 书厚 0 或遍数 0 进入 Empty；
 * 失败数 = 压力非法进入 Failed；厚零数 / 遍零数 / 压力非法数 分类打点。
 */
data class GiltblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val thickZeroCount: Int = 0,
    val passZeroCount: Int = 0,
    val pressureIllegalCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "thickZeroCount" to thickZeroCount,
        "passZeroCount" to passZeroCount,
        "pressureIllegalCount" to pressureIllegalCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GiltblankStats = GiltblankStats()
    }
}
