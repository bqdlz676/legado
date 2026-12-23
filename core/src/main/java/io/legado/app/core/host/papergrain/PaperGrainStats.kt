package io.legado.app.core.host.papergrain

/**
 * 宣纸纤维纹理统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 纸张种类不被接受；钳制数 = scale / 对比度越界被钳回；
 * 封顶数 = 纤维密度触及上沿；抑制数 = 放大后颗粒被隐藏；成功数 = 被接受并改了状态的事件。
 */
data class PaperGrainStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val saturatedCount: Int = 0,
    val suppressedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "saturatedCount" to saturatedCount,
        "suppressedCount" to suppressedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PaperGrainStats = PaperGrainStats()
    }
}
