package io.legado.app.core.host.waveblank

/**
 * 空态审查统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数本包恒为 0，保留字段位对齐契约；
 * 非法数 = 负时刻 / 波长为负 / 振幅为负 / 版心为负次数；钳制数 = 平纹降级次数；
 * 顺延数恒为 0；占位数 = 波长为 0 / 版心为 0 的空态次数；
 * 完成数 = 审查出就绪面孔的次数。
 */
data class WaveblankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WaveblankStats = WaveblankStats()
    }
}
