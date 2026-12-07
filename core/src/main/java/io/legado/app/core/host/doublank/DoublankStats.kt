package io.legado.app.core.host.doublank

/**
 * 空态统计只读快照（为什么独立：埋点关心的是出现哪一类空态；
 * 适用条件：每次 [DoublankHost.assemble] 调一次 [of]）。
 *
 * 口径：noTextCount 无原文；noMarkCount 未标注；overCount 超上限；
 * notBlankCount 不该显示空态；failedCount 入参非法；degradedCount 缺插画降级。
 */
data class DoublankStats(
    val noTextCount: Int = 0,
    val noMarkCount: Int = 0,
    val overCount: Int = 0,
    val notBlankCount: Int = 0,
    val failedCount: Int = 0,
    val degradedCount: Int = 0
) {
    val total: Int
        get() = noTextCount + noMarkCount + overCount + notBlankCount + failedCount + degradedCount

    /** 真正需要显示空态的次数（三类空态之和）。 */
    val blankTotal: Int
        get() = noTextCount + noMarkCount + overCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: DoublankResult): String = when (result) {
            is DoublankResult.Ready -> STATE_READY
            is DoublankResult.Degraded -> STATE_DEGRADED
            is DoublankResult.Empty -> STATE_EMPTY
            is DoublankResult.Failed -> STATE_FAILED
        }

        fun of(result: DoublankResult): DoublankStats = when (result) {
            is DoublankResult.Ready -> when (result.kind) {
                DoublankKind.NO_TEXT -> DoublankStats(noTextCount = 1)
                DoublankKind.NO_MARK -> DoublankStats(noMarkCount = 1)
                DoublankKind.OVER_LIMIT -> DoublankStats(overCount = 1)
                else -> DoublankStats(notBlankCount = 1)
            }

            is DoublankResult.Degraded -> DoublankStats(degradedCount = 1)
            is DoublankResult.Empty -> DoublankStats(notBlankCount = 1)
            is DoublankResult.Failed -> DoublankStats(failedCount = 1)
        }

        fun merge(a: DoublankStats, b: DoublankStats): DoublankStats = DoublankStats(
            noTextCount = a.noTextCount + b.noTextCount,
            noMarkCount = a.noMarkCount + b.noMarkCount,
            overCount = a.overCount + b.overCount,
            notBlankCount = a.notBlankCount + b.notBlankCount,
            failedCount = a.failedCount + b.failedCount,
            degradedCount = a.degradedCount + b.degradedCount
        )
    }
}
