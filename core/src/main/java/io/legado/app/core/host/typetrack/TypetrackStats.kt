package io.legado.app.core.host.typetrack

/**
 * 字距量宽统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 就绪次数 = 模式与字数均有效的量宽次数；
 * - 降级次数 = 字数为零的量宽次数；
 * - 失败次数 = 字号非正或字数为负的量宽次数；
 * - 提前换行次数 = 松排触发提前换行的次数；
 * - 复位次数 = Reset 事件累计。
 */
data class TypetrackStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val earlyWrapCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "earlyWrapCount" to earlyWrapCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TypetrackStats = TypetrackStats()
    }
}
