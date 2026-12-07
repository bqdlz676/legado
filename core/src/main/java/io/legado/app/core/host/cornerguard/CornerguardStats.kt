package io.legado.app.core.host.cornerguard

/**
 * 护角诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与边长；
 * 适用条件：每次 [CornerguardHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 边长够包；degradedCount 过厚需加长；
 * emptyCount 边长或厚度为零；failedCount 输入为负。
 */
data class CornerguardStats(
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

        fun stateOf(result: CornerguardResult): String = when (result) {
            is CornerguardResult.Ready -> STATE_READY
            is CornerguardResult.Degraded -> STATE_DEGRADED
            is CornerguardResult.Empty -> STATE_EMPTY
            is CornerguardResult.Failed -> STATE_FAILED
        }

        fun of(result: CornerguardResult): CornerguardStats = when (result) {
            is CornerguardResult.Ready -> CornerguardStats(readyCount = 1)
            is CornerguardResult.Degraded -> CornerguardStats(degradedCount = 1)
            is CornerguardResult.Empty -> CornerguardStats(emptyCount = 1)
            is CornerguardResult.Failed -> CornerguardStats(failedCount = 1)
        }

        fun merge(a: CornerguardStats, b: CornerguardStats): CornerguardStats = CornerguardStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
