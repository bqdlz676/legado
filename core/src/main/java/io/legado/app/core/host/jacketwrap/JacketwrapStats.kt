package io.legado.app.core.host.jacketwrap

/**
 * 护封套合诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与包边宽；
 * 适用条件：每次 [JacketwrapHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 包边充足；degradedCount 包边不足需接长；
 * emptyCount 封宽或封高为零；failedCount 输入为负。
 */
data class JacketwrapStats(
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

        fun stateOf(result: JacketwrapResult): String = when (result) {
            is JacketwrapResult.Ready -> STATE_READY
            is JacketwrapResult.Degraded -> STATE_DEGRADED
            is JacketwrapResult.Empty -> STATE_EMPTY
            is JacketwrapResult.Failed -> STATE_FAILED
        }

        fun of(result: JacketwrapResult): JacketwrapStats = when (result) {
            is JacketwrapResult.Ready -> JacketwrapStats(readyCount = 1)
            is JacketwrapResult.Degraded -> JacketwrapStats(degradedCount = 1)
            is JacketwrapResult.Empty -> JacketwrapStats(emptyCount = 1)
            is JacketwrapResult.Failed -> JacketwrapStats(failedCount = 1)
        }

        fun merge(a: JacketwrapStats, b: JacketwrapStats): JacketwrapStats = JacketwrapStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
