package io.legado.app.core.host.pondblank

/**
 * 兜底批次台账：按六类病态分别计数，另记恢复与兜底次数、类别序列。
 *
 * 为什么分类计数：壳层要区分是缺报（空断面）、换算误差（NaN）还是录入极值，
 * 混在一个失败数里定位不到数据源。
 * 为什么留类别序列：同一来源反复出现同一类病态，说明是固定录入环节出错，
 * 单看计数分不清是分散偶发还是集中复发。
 */
data class PondblankStats(
    val eventTotal: Int,
    val normalCount: Int,
    val emptyCount: Int,
    val zeroSlopeCount: Int,
    val negWidthCount: Int,
    val allNanCount: Int,
    val hugeCount: Int,
    val tinyCount: Int,
    val recoveredCount: Int,
    val fallbackCount: Int,
    val kindSequence: List<BlankKind>,
) {
    companion object {
        /** 空台账哨兵。 */
        val Empty = PondblankStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, emptyList())
    }

    /** 记一次结论；类别计数器与恢复/兜底计数器同步累加。 */
    fun record(outcome: PondBlankOutcome): PondblankStats {
        val kindPart = when (outcome.kind) {
            BlankKind.NORMAL -> copy(normalCount = normalCount + 1)
            BlankKind.EMPTY_SECTION -> copy(emptyCount = emptyCount + 1)
            BlankKind.ZERO_SLOPE -> copy(zeroSlopeCount = zeroSlopeCount + 1)
            BlankKind.NEGATIVE_WIDTH -> copy(negWidthCount = negWidthCount + 1)
            BlankKind.ALL_NAN -> copy(allNanCount = allNanCount + 1)
            BlankKind.HUGE_VALUE -> copy(hugeCount = hugeCount + 1)
            BlankKind.TINY_VALUE -> copy(tinyCount = tinyCount + 1)
        }
        return kindPart.copy(
            eventTotal = eventTotal + 1,
            recoveredCount = recoveredCount + if (outcome.reason == BlankReason.RECOVERED) 1 else 0,
            fallbackCount = fallbackCount + if (outcome.fallbackUsed) 1 else 0,
            kindSequence = kindSequence + outcome.kind,
        )
    }

    /** 病态占比；无事件回 0.0。 */
    val issueRate: Double
        get() = if (eventTotal == 0) 0.0 else (eventTotal - normalCount).toDouble() / eventTotal

    /** 出现过的病态类别种数；供壳层判断问题面有多宽。 */
    val distinctIssueKinds: Int
        get() = kindSequence.filter { it != BlankKind.NORMAL }.distinct().size

    /** 最近一次类别；无记录回 null 由壳层判空。 */
    val lastKind: BlankKind?
        get() = kindSequence.lastOrNull()

    /** 出现过的病态类别去重表，按首次出现顺序。 */
    fun issueKindsPresent(): List<BlankKind> =
        kindSequence.filter { it != BlankKind.NORMAL }.distinct()

    /** 恢复成功占比；无事件回 0.0。 */
    val recoveredRate: Double
        get() = if (eventTotal == 0) 0.0 else recoveredCount.toDouble() / eventTotal

    /** 动用兜底哨兵的占比；无事件回 0.0。 */
    val fallbackRate: Double
        get() = if (eventTotal == 0) 0.0 else fallbackCount.toDouble() / eventTotal
}
