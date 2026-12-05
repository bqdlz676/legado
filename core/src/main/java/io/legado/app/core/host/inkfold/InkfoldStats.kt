package io.legado.app.core.host.inkfold

/**
 * 墨褶统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 去重数 = 相同 foldIndex 折叠保留先到者；钳制数 = 距离 / 积深越界被钳回；
 * 空折痕数 = 载入空序列、inkDepth 恒 0 的次数；非法数 = 非有限浮点输入落 Failed 的次数；
 * 成功数 = 被接受并改了状态的事件。
 */
data class InkfoldStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val dedupedCount: Int = 0,
    val clampedCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "dedupedCount" to dedupedCount,
        "clampedCount" to clampedCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkfoldStats = InkfoldStats()
    }
}
