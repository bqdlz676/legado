package io.legado.app.core.host.doumark

/**
 * 标注统计只读快照（为什么独立：埋点只用计数，不参与渲染判定；
 * 适用条件：每次 [DoumarkHost.apply] 调一次 [of]）。
 *
 * 口径：readyCount 全部标注落位；degradedCount 有越界被丢；emptyCount 无标注；
 * failedCount 原文为空；insertedTotal 累计插入数；droppedTotal 累计丢弃数。
 */
data class DoumarkStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val insertedTotal: Int = 0,
    val droppedTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    /** 丢弃率千分比，用于发现前端传了错位坐标。 */
    val dropRate: Int
        get() {
            val all = insertedTotal + droppedTotal
            return if (all == 0) 0 else droppedTotal * 1000 / all
        }

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: DoumarkResult): String = when (result) {
            is DoumarkResult.Ready -> STATE_READY
            is DoumarkResult.Degraded -> STATE_DEGRADED
            is DoumarkResult.Empty -> STATE_EMPTY
            is DoumarkResult.Failed -> STATE_FAILED
        }

        fun of(result: DoumarkResult): DoumarkStats = when (result) {
            is DoumarkResult.Ready -> DoumarkStats(
                readyCount = 1,
                insertedTotal = result.inserted
            )

            is DoumarkResult.Degraded -> DoumarkStats(
                degradedCount = 1,
                insertedTotal = result.points.size,
                droppedTotal = result.dropped
            )

            is DoumarkResult.Empty -> DoumarkStats(emptyCount = 1)
            is DoumarkResult.Failed -> DoumarkStats(failedCount = 1)
        }

        fun merge(a: DoumarkStats, b: DoumarkStats): DoumarkStats = DoumarkStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            insertedTotal = a.insertedTotal + b.insertedTotal,
            droppedTotal = a.droppedTotal + b.droppedTotal
        )
    }
}
