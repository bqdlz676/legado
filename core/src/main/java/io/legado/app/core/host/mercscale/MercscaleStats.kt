package io.legado.app.core.host.mercscale

/**
 * 比例尺统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：readyCount 换算成功；degradedCount 跨度偏窄建议放大；
 * emptyCount 视口未载入；failedCount 非法缩放档 / dpi / 宽被挡回。
 * 为什么独立：埋点只关心落在哪一态，不关心米数与条长。
 */
data class MercscaleStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    /** 冻结一帧只读上报；键名固定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
    )

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: MercscaleResult): String = when (result) {
            is MercscaleResult.Ready -> STATE_READY
            is MercscaleResult.Degraded -> STATE_DEGRADED
            is MercscaleResult.Empty -> STATE_EMPTY
            is MercscaleResult.Failed -> STATE_FAILED
        }

        fun of(result: MercscaleResult): MercscaleStats = when (result) {
            is MercscaleResult.Ready -> MercscaleStats(readyCount = 1)
            is MercscaleResult.Degraded -> MercscaleStats(degradedCount = 1)
            is MercscaleResult.Empty -> MercscaleStats(emptyCount = 1)
            is MercscaleResult.Failed -> MercscaleStats(failedCount = 1)
        }

        fun merge(a: MercscaleStats, b: MercscaleStats): MercscaleStats = MercscaleStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
        )
    }
}
