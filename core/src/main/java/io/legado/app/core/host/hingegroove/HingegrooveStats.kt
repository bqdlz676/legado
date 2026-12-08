package io.legado.app.core.host.hingegroove

/**
 * 压槽折角统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案；
 * 适用条件：每次 [HingegrooveHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 折角充裕；degradedCount 角度不足需加深；
 * emptyCount 槽深为零；failedCount 负值或封厚非法。
 */
data class HingegrooveStats(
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

        fun stateOf(result: HingegrooveResult): String = when (result) {
            is HingegrooveResult.Ready -> STATE_READY
            is HingegrooveResult.Degraded -> STATE_DEGRADED
            is HingegrooveResult.Empty -> STATE_EMPTY
            is HingegrooveResult.Failed -> STATE_FAILED
        }

        fun of(result: HingegrooveResult): HingegrooveStats = when (result) {
            is HingegrooveResult.Ready -> HingegrooveStats(readyCount = 1)
            is HingegrooveResult.Degraded -> HingegrooveStats(degradedCount = 1)
            is HingegrooveResult.Empty -> HingegrooveStats(emptyCount = 1)
            is HingegrooveResult.Failed -> HingegrooveStats(failedCount = 1)
        }

        fun merge(a: HingegrooveStats, b: HingegrooveStats): HingegrooveStats = HingegrooveStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
