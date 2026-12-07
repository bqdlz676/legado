package io.legado.app.core.host.warmstat

/**
 * 命中率统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 达标数 = 采样后命中率达阈值的次数；
 * - 未达标数 = 采样后命中率低于阈值的次数；
 * - 零发起数 = 发起数为 0 被除零保护接住的次数；
 * - 拒数 = 计数为负或命中大于发起被挡回的次数；
 * - 降级数 = 发生过夹紧或口径回退的采样次数。
 */
data class WarmstatStats(
    val eventTotal: Int = 0,
    val qualifiedCount: Int = 0,
    val belowCount: Int = 0,
    val zeroCount: Int = 0,
    val rejectedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "qualifiedCount" to qualifiedCount,
        "belowCount" to belowCount,
        "zeroCount" to zeroCount,
        "rejectedCount" to rejectedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WarmstatStats = WarmstatStats()
    }
}
