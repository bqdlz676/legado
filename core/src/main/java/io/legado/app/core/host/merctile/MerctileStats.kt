package io.legado.app.core.host.merctile

/**
 * 瓦片定位统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：readyCount 定位成功；degradedCount 落在瓦片边界；
 * emptyCount 未载入像素；failedCount 越界 / 非法缩放档被挡回。
 * 为什么独立：埋点只关心落在哪一态，不关心瓦片号与像素值。
 */
data class MerctileStats(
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

        fun stateOf(result: MerctileResult): String = when (result) {
            is MerctileResult.Ready -> STATE_READY
            is MerctileResult.Degraded -> STATE_DEGRADED
            is MerctileResult.Empty -> STATE_EMPTY
            is MerctileResult.Failed -> STATE_FAILED
        }

        fun of(result: MerctileResult): MerctileStats = when (result) {
            is MerctileResult.Ready -> MerctileStats(readyCount = 1)
            is MerctileResult.Degraded -> MerctileStats(degradedCount = 1)
            is MerctileResult.Empty -> MerctileStats(emptyCount = 1)
            is MerctileResult.Failed -> MerctileStats(failedCount = 1)
        }

        fun merge(a: MerctileStats, b: MerctileStats): MerctileStats = MerctileStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
        )
    }
}
