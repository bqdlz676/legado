package io.legado.app.core.host.marginblank

/**
 * 空态装配只读统计快照。
 * 为什么独立：埋点只看命中了哪类空态，不读文案与锚点；
 * 适用条件：每次 [MarginblankHost.assemble] 调一次 [of]，跨页用 [merge] 累加。
 *
 * 口径：noNoteCount 无批注；pageZeroCount 页高为 0；anchorOobCount 锚点越界；
 * degradedCount 撞车降级；emptyCount 非空态；failedCount 入参非法。
 */
data class MarginblankStats(
    val noNoteCount: Int = 0,
    val pageZeroCount: Int = 0,
    val anchorOobCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0
) {
    val total: Int
        get() = noNoteCount + pageZeroCount + anchorOobCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: MarginblankResult): String = when (result) {
            is MarginblankResult.Ready -> STATE_READY
            is MarginblankResult.Degraded -> STATE_DEGRADED
            is MarginblankResult.Empty -> STATE_EMPTY
            is MarginblankResult.Failed -> STATE_FAILED
        }

        fun of(result: MarginblankResult): MarginblankStats = when (result) {
            is MarginblankResult.Ready -> when (result.kind) {
                MarginblankKind.NO_NOTE -> MarginblankStats(noNoteCount = 1)
                MarginblankKind.PAGE_ZERO -> MarginblankStats(pageZeroCount = 1)
                MarginblankKind.ANCHOR_OOB -> MarginblankStats(anchorOobCount = 1)
                else -> MarginblankStats(emptyCount = 1)
            }

            is MarginblankResult.Degraded -> MarginblankStats(degradedCount = 1)
            is MarginblankResult.Empty -> MarginblankStats(emptyCount = 1)
            is MarginblankResult.Failed -> MarginblankStats(failedCount = 1)
        }

        fun merge(a: MarginblankStats, b: MarginblankStats): MarginblankStats = MarginblankStats(
            noNoteCount = a.noNoteCount + b.noNoteCount,
            pageZeroCount = a.pageZeroCount + b.pageZeroCount,
            anchorOobCount = a.anchorOobCount + b.anchorOobCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
