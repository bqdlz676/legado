package io.legado.app.core.host.mercproj

/**
 * 墨卡托投影统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：readyCount 正反算成功；degradedCount 高纬降级；
 * emptyCount 未载入坐标；failedCount 越界 / 非法缩放档被挡回。
 * 为什么独立：埋点只关心落在哪一态，不关心像素值本身；判定与上报两条口径分开。
 */
data class MercprojStats(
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

        fun stateOf(result: MercprojResult): String = when (result) {
            is MercprojResult.Ready -> STATE_READY
            is MercprojResult.Degraded -> STATE_DEGRADED
            is MercprojResult.Empty -> STATE_EMPTY
            is MercprojResult.Failed -> STATE_FAILED
        }

        fun of(result: MercprojResult): MercprojStats = when (result) {
            is MercprojResult.Ready -> MercprojStats(readyCount = 1)
            is MercprojResult.Degraded -> MercprojStats(degradedCount = 1)
            is MercprojResult.Empty -> MercprojStats(emptyCount = 1)
            is MercprojResult.Failed -> MercprojStats(failedCount = 1)
        }

        fun merge(a: MercprojStats, b: MercprojStats): MercprojStats = MercprojStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
        )
    }
}
