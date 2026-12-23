package io.legado.app.core.host.jacketpeak

/**
 * 上沿对位诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与下移量；
 * 适用条件：每次 [JacketpeakHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 对位正常；degradedCount 露出内封需下移；
 * emptyCount 书高为零；failedCount 输入为负。
 */
data class JacketpeakStats(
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

        fun stateOf(result: JacketpeakResult): String = when (result) {
            is JacketpeakResult.Ready -> STATE_READY
            is JacketpeakResult.Degraded -> STATE_DEGRADED
            is JacketpeakResult.Empty -> STATE_EMPTY
            is JacketpeakResult.Failed -> STATE_FAILED
        }

        fun of(result: JacketpeakResult): JacketpeakStats = when (result) {
            is JacketpeakResult.Ready -> JacketpeakStats(readyCount = 1)
            is JacketpeakResult.Degraded -> JacketpeakStats(degradedCount = 1)
            is JacketpeakResult.Empty -> JacketpeakStats(emptyCount = 1)
            is JacketpeakResult.Failed -> JacketpeakStats(failedCount = 1)
        }

        fun merge(a: JacketpeakStats, b: JacketpeakStats): JacketpeakStats = JacketpeakStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
