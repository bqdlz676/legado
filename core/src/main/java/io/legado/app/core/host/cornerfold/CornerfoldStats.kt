package io.legado.app.core.host.cornerfold

/**
 * 折角诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与折宽；
 * 适用条件：每次 [CornerfoldHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 折角不盖字；degradedCount 折过宽压字；
 * emptyCount 页宽或折边长为零；failedCount 输入为负。
 */
data class CornerfoldStats(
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

        fun stateOf(result: CornerfoldResult): String = when (result) {
            is CornerfoldResult.Ready -> STATE_READY
            is CornerfoldResult.Degraded -> STATE_DEGRADED
            is CornerfoldResult.Empty -> STATE_EMPTY
            is CornerfoldResult.Failed -> STATE_FAILED
        }

        fun of(result: CornerfoldResult): CornerfoldStats = when (result) {
            is CornerfoldResult.Ready -> CornerfoldStats(readyCount = 1)
            is CornerfoldResult.Degraded -> CornerfoldStats(degradedCount = 1)
            is CornerfoldResult.Empty -> CornerfoldStats(emptyCount = 1)
            is CornerfoldResult.Failed -> CornerfoldStats(failedCount = 1)
        }

        fun merge(a: CornerfoldStats, b: CornerfoldStats): CornerfoldStats = CornerfoldStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
