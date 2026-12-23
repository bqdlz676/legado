package io.legado.app.core.host.giltburnish

/**
 * 刷金打磨统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一次 diagnose；就绪数 = 进入 Ready；
 * 降级数 = 进入 Degraded；空态数 = 进入 Empty；失败数 = 进入 Failed；
 * 钳制数 = 压力或光泽度越界被钳回；未达标数 = 反射强度低于阈值 700。
 */
data class GiltburnishStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val clampedCount: Int = 0,
    val belowCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "clampedCount" to clampedCount,
        "belowCount" to belowCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GiltburnishStats = GiltburnishStats()
    }
}
