package io.legado.app.core.host.inktable

/**
 * 墨案统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非有限输入拒入；
 * clampedCount = deskWidth / x / y 越界被钳；dedupedCount = 同名去重；
 * trimmedCount = 超 6 件裁前 6；remappedCount = 宽度变化触发 x 重映射。
 * 空序列记 Empty，不除零。
 */
data class InktableStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val trimmedCount: Int = 0,
    val remappedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "trimmedCount" to trimmedCount,
        "remappedCount" to remappedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InktableStats = InktableStats()
    }
}
