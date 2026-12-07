package io.legado.app.core.host.skinblend

/**
 * 皮肤混算统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 打包色值非法或权重 NaN 被挡回；
 * 权重钳制数 = 权重越界被钳回 [0, 1]；通道钳制数 = 通道越界被钳回 [0, 255]；
 * 成功数 = 被接受并改了状态的混算。本包无去重 / 填充支路，对应字段不设。
 */
data class SkinblendStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val weightClampedCount: Int = 0,
    val channelClampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "weightClampedCount" to weightClampedCount,
        "channelClampedCount" to channelClampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SkinblendStats = SkinblendStats()
    }
}
