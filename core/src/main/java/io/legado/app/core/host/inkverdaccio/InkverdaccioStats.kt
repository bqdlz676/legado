package io.legado.app.core.host.inkverdaccio

/**
 * 混算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非有限不透明度丢弃；
 * clampedCount = 通道 / 不透明度越界被钳；blendedCount = 成功落叠色混算的次数。
 * 空序列记 Empty，不除零。
 */
data class InkverdaccioStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val blendedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "blendedCount" to blendedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkverdaccioStats = InkverdaccioStats()
    }
}
