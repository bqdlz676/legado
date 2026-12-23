package io.legado.app.core.host.skintoken

/**
 * 皮肤令牌统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 覆盖色打包非法被挡回；
 * 回退数 = 走过默认色回退支路的令牌数；覆盖数 = 落到有效覆盖色的令牌数；
 * 成功数 = 被接受并改了状态的解析。本包无去重支路，对应字段不设。
 */
data class SkintokenStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val fallbackCount: Int = 0,
    val overrideCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "fallbackCount" to fallbackCount,
        "overrideCount" to overrideCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SkintokenStats = SkintokenStats()
    }
}
