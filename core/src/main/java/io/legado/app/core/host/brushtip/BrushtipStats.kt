package io.legado.app.core.host.brushtip

/**
 * 笔锋统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非有限采样丢弃；
 * clampedCount = speed / pressure 越界被钳；trimmedCount = 超容量丢最旧；
 * taperedCount = End 触发回锋计算。空序列记 Empty，不除零。
 */
data class BrushtipStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val trimmedCount: Int = 0,
    val taperedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "trimmedCount" to trimmedCount,
        "taperedCount" to taperedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BrushtipStats = BrushtipStats()
    }
}
