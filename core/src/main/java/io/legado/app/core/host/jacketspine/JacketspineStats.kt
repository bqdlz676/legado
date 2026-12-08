package io.legado.app.core.host.jacketspine

/**
 * 书脊诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与脊线偏移；
 * 适用条件：每次 [JacketspineHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 余量充足；degradedCount 余量偏紧需压线；
 * emptyCount 脊宽为零；failedCount 脊宽为负或纸厚非法。
 */
data class JacketspineStats(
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

        fun stateOf(result: JacketspineResult): String = when (result) {
            is JacketspineResult.Ready -> STATE_READY
            is JacketspineResult.Degraded -> STATE_DEGRADED
            is JacketspineResult.Empty -> STATE_EMPTY
            is JacketspineResult.Failed -> STATE_FAILED
        }

        fun of(result: JacketspineResult): JacketspineStats = when (result) {
            is JacketspineResult.Ready -> JacketspineStats(readyCount = 1)
            is JacketspineResult.Degraded -> JacketspineStats(degradedCount = 1)
            is JacketspineResult.Empty -> JacketspineStats(emptyCount = 1)
            is JacketspineResult.Failed -> JacketspineStats(failedCount = 1)
        }

        fun merge(a: JacketspineStats, b: JacketspineStats): JacketspineStats = JacketspineStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
