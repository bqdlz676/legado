package io.legado.app.core.host.mercblank

/**
 * 空态诊断统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：readyCount 输入合法；degradedCount 高纬降级；
 * emptyCount 坐标未载入；failedCount 三类非法输入被挡回。
 * 为什么独立：埋点只关心落在哪一空态，不关心文案与坐标值。
 */
data class MercblankStats(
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

        fun stateOf(result: MercblankResult): String = when (result) {
            is MercblankResult.Ready -> STATE_READY
            is MercblankResult.Degraded -> STATE_DEGRADED
            is MercblankResult.Empty -> STATE_EMPTY
            is MercblankResult.Failed -> STATE_FAILED
        }

        fun of(result: MercblankResult): MercblankStats = when (result) {
            is MercblankResult.Ready -> MercblankStats(readyCount = 1)
            is MercblankResult.Degraded -> MercblankStats(degradedCount = 1)
            is MercblankResult.Empty -> MercblankStats(emptyCount = 1)
            is MercblankResult.Failed -> MercblankStats(failedCount = 1)
        }

        fun merge(a: MercblankStats, b: MercblankStats): MercblankStats = MercblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
        )
    }
}
