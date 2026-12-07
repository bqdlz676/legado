package io.legado.app.core.host.hingeswing

/**
 * 翻页轴位移统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案；
 * 适用条件：每次 [HingeswingHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 位移安全；degradedCount 撕页风险；
 * emptyCount 轴长为零；failedCount 负值、角度越界或轴长非法。
 */
data class HingeswingStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: HingeswingResult): String = when (result) {
            is HingeswingResult.Ready -> STATE_READY
            is HingeswingResult.Degraded -> STATE_DEGRADED
            is HingeswingResult.Empty -> STATE_EMPTY
            is HingeswingResult.Failed -> STATE_FAILED
        }

        fun of(result: HingeswingResult): HingeswingStats = when (result) {
            is HingeswingResult.Ready -> HingeswingStats(readyCount = 1)
            is HingeswingResult.Degraded -> HingeswingStats(degradedCount = 1)
            is HingeswingResult.Empty -> HingeswingStats(emptyCount = 1)
            is HingeswingResult.Failed -> HingeswingStats(failedCount = 1)
        }

        fun merge(a: HingeswingStats, b: HingeswingStats): HingeswingStats = HingeswingStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
