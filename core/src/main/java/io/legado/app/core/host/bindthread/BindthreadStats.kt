package io.legado.app.core.host.bindthread

/**
 * 锁线耗线统计只读快照。
 * 为什么独立：观测只累加线长与道数，不参与几何判定；
 * 适用条件：每次 [BindthreadHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常几何；degradedCount 帖薄提示；emptyCount 无帖无页；
 * failedCount 入参非法；threadTotal 累计总耗线；passTotal 累计锁线道数。
 */
data class BindthreadStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val threadTotal: Int = 0,
    val passTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BindthreadResult): String = when (result) {
            is BindthreadResult.Ready -> STATE_READY
            is BindthreadResult.Degraded -> STATE_DEGRADED
            is BindthreadResult.Empty -> STATE_EMPTY
            is BindthreadResult.Failed -> STATE_FAILED
        }

        fun of(result: BindthreadResult): BindthreadStats = when (result) {
            is BindthreadResult.Ready -> BindthreadStats(
                readyCount = 1,
                threadTotal = result.totalThread,
                passTotal = result.lockPasses
            )

            is BindthreadResult.Degraded -> BindthreadStats(
                degradedCount = 1,
                threadTotal = result.totalThread,
                passTotal = result.lockPasses
            )

            is BindthreadResult.Empty -> BindthreadStats(emptyCount = 1)
            is BindthreadResult.Failed -> BindthreadStats(failedCount = 1)
        }

        fun merge(a: BindthreadStats, b: BindthreadStats): BindthreadStats = BindthreadStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            threadTotal = a.threadTotal + b.threadTotal,
            passTotal = a.passTotal + b.passTotal
        )
    }
}
