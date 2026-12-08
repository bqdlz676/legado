package io.legado.app.core.host.jacketblank

/**
 * 护封空态诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案与原始三项；
 * 适用条件：每次 [JacketblankHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 三项齐备；degradedCount 预留降级；
 * emptyCount 封宽或书高为零；failedCount 书厚非法或书高为负。
 */
data class JacketblankStats(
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

        fun stateOf(result: JacketblankResult): String = when (result) {
            is JacketblankResult.Ready -> STATE_READY
            is JacketblankResult.Degraded -> STATE_DEGRADED
            is JacketblankResult.Empty -> STATE_EMPTY
            is JacketblankResult.Failed -> STATE_FAILED
        }

        fun of(result: JacketblankResult): JacketblankStats = when (result) {
            is JacketblankResult.Ready -> JacketblankStats(readyCount = 1)
            is JacketblankResult.Degraded -> JacketblankStats(degradedCount = 1)
            is JacketblankResult.Empty -> JacketblankStats(emptyCount = 1)
            is JacketblankResult.Failed -> JacketblankStats(failedCount = 1)
        }

        fun merge(a: JacketblankStats, b: JacketblankStats): JacketblankStats = JacketblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
