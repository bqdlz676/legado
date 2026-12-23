package io.legado.app.core.host.slipcasedraw

/**
 * 抽拉统计只读快照。
 * 为什么独立：观测只累加比例、剩余厚与露出次数，不参与露出判定；
 * 适用条件：每次 [SlipcasedrawHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常抽拉；degradedCount 超抽收口；emptyCount 套内无书；
 * failedCount 入参非法；ratioTotal 累计抽出千分比；remainingTotal 累计剩余厚；
 * revealedCount 累计露出书名次数。
 */
data class SlipcasedrawStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val ratioTotal: Int = 0,
    val remainingTotal: Int = 0,
    val revealedCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: SlipcasedrawResult): String = when (result) {
            is SlipcasedrawResult.Ready -> STATE_READY
            is SlipcasedrawResult.Degraded -> STATE_DEGRADED
            is SlipcasedrawResult.Empty -> STATE_EMPTY
            is SlipcasedrawResult.Failed -> STATE_FAILED
        }

        fun of(result: SlipcasedrawResult): SlipcasedrawStats = when (result) {
            is SlipcasedrawResult.Ready -> SlipcasedrawStats(
                readyCount = 1,
                ratioTotal = result.ratioMilli,
                remainingTotal = result.remainingThickness,
                revealedCount = if (result.titleRevealed) 1 else 0
            )

            is SlipcasedrawResult.Degraded -> SlipcasedrawStats(
                degradedCount = 1,
                ratioTotal = result.ratioMilli,
                remainingTotal = result.remainingThickness
            )

            is SlipcasedrawResult.Empty -> SlipcasedrawStats(emptyCount = 1)
            is SlipcasedrawResult.Failed -> SlipcasedrawStats(failedCount = 1)
        }

        fun merge(a: SlipcasedrawStats, b: SlipcasedrawStats): SlipcasedrawStats = SlipcasedrawStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            ratioTotal = a.ratioTotal + b.ratioTotal,
            remainingTotal = a.remainingTotal + b.remainingTotal,
            revealedCount = a.revealedCount + b.revealedCount
        )
    }
}
