package io.legado.app.core.host.driftlock

/**
 * 锁定判定统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一条事件；
 * - toggleCount = 已处理的开关采样条数；
 * - lockCount = 落入锁定态的采样条数；unlockCount = 放开漂移的采样条数；
 * - blockedCount = 锁定且仍有位移、被拦住漂移的次数；
 * - zeroedCount = 锁定时位移已归零的次数；
 * - failedCount = 非法通道事件进入 Failed 的次数；
 * - recoveredFramesTotal = 恢复帧数累计和；peakLockedAbs = 历史锁定位移长度峰值。
 */
data class LockStats(
    val eventTotal: Int = 0,
    val toggleCount: Int = 0,
    val lockCount: Int = 0,
    val unlockCount: Int = 0,
    val blockedCount: Int = 0,
    val zeroedCount: Int = 0,
    val failedCount: Int = 0,
    val recoveredFramesTotal: Int = 0,
    val peakLockedAbs: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "toggleCount" to toggleCount,
        "lockCount" to lockCount,
        "unlockCount" to unlockCount,
        "blockedCount" to blockedCount,
        "zeroedCount" to zeroedCount,
        "failedCount" to failedCount,
        "recoveredFramesTotal" to recoveredFramesTotal,
        "peakLockedAbs" to peakLockedAbs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LockStats = LockStats()
    }
}
