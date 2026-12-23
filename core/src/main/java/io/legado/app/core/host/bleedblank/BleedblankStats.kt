package io.legado.app.core.host.bleedblank

/**
 * 空态统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐各包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未判定 / Failed 下被挡回的动作；
 * 墨量零数 = 命中墨量为 0 的判定；非法吸水性数 = 吸水性越界的判定；
 * 半径零数 = 半径为 0（或负）的判定；正常数 = 非空态判定。
 */
data class BlankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val inkZeroCount: Int = 0,
    val absorbencyIllegalCount: Int = 0,
    val radiusZeroCount: Int = 0,
    val normalCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "inkZeroCount" to inkZeroCount,
        "absorbencyIllegalCount" to absorbencyIllegalCount,
        "radiusZeroCount" to radiusZeroCount,
        "normalCount" to normalCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BlankStats = BlankStats()
    }
}
