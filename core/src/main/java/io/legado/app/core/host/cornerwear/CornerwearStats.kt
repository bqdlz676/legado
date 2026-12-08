package io.legado.app.core.host.cornerwear

/**
 * 磨损诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与磨损度；
 * 适用条件：每次 [CornerwearHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 磨损轻度；degradedCount 偏重或破角；
 * emptyCount 尚未翻动；failedCount 次数为负或等级非法。
 */
data class CornerwearStats(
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

        fun stateOf(result: CornerwearResult): String = when (result) {
            is CornerwearResult.Ready -> STATE_READY
            is CornerwearResult.Degraded -> STATE_DEGRADED
            is CornerwearResult.Empty -> STATE_EMPTY
            is CornerwearResult.Failed -> STATE_FAILED
        }

        fun of(result: CornerwearResult): CornerwearStats = when (result) {
            is CornerwearResult.Ready -> CornerwearStats(readyCount = 1)
            is CornerwearResult.Degraded -> CornerwearStats(degradedCount = 1)
            is CornerwearResult.Empty -> CornerwearStats(emptyCount = 1)
            is CornerwearResult.Failed -> CornerwearStats(failedCount = 1)
        }

        fun merge(a: CornerwearStats, b: CornerwearStats): CornerwearStats = CornerwearStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
