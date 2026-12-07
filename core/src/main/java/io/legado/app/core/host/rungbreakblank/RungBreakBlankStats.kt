package io.legado.app.core.host.rungbreakblank

/**
 * 六种兜底累计统计（RungBreakBlankStats）。
 *
 * 值对象：不持宿主引用，不手写 copy/equals/hashCode。
 * 六种兜底分别计数，正常件单列；可恢复件只统计带修改建议的兜底件，
 * 便于台账看出哪类畸形入参最多、改料改参后能否复用。
 */
data class BlankStats(

    /** 累计判定次数。 */
    val inspections: Long,

    /** 正常件数。 */
    val normalCount: Long,

    /** 兜底件数（六种之和）。 */
    val fallbackCount: Long,

    /** 可恢复兜底件数：改参或换料后可复用。 */
    val recoverableCount: Long,

    /** 回填默认规格件数。 */
    val filledDefaultCount: Long,

    /** 累计毛病参数个数。 */
    val totalIssues: Long,

    /** 空梯形件数。 */
    val emptyShapeCount: Long,

    /** 零梃径件数。 */
    val zeroStileCount: Long,

    /** 负向参数件数。 */
    val negativeSpacingCount: Long,

    /** 全 NaN 件数。 */
    val allNanCount: Long,

    /** 极巨件数。 */
    val oversizeCount: Long,

    /** 极微件数。 */
    val undersizeCount: Long,
) {

    /** 快照：返回自身只读视图。 */
    fun snapshot(): BlankStats = this

    companion object {

        /** 空统计。 */
        val Empty: BlankStats = BlankStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 累加一次兜底判定；按类别分流到对应计数，正常件不进兜底。 */
        fun accumulate(prev: BlankStats, state: BlankState): BlankStats {
            when (state) {
                is BlankState.Idle -> {
                    return prev
                }
                is BlankState.Guarded -> {
                    val spec = state.spec
                    val base = prev.copy(
                        inspections = prev.inspections + 1,
                        recoverableCount = if (spec.recoverable) prev.recoverableCount + 1 else prev.recoverableCount,
                        filledDefaultCount = if (spec.filledDefault) prev.filledDefaultCount + 1 else prev.filledDefaultCount,
                        totalIssues = prev.totalIssues + spec.issueCount.toLong(),
                    )
                    return when (spec.kind) {
                        FallbackKind.Normal -> base.copy(normalCount = base.normalCount + 1)
                        FallbackKind.EmptyShape -> base.copy(
                            fallbackCount = base.fallbackCount + 1,
                            emptyShapeCount = base.emptyShapeCount + 1,
                        )
                        FallbackKind.ZeroStile -> base.copy(
                            fallbackCount = base.fallbackCount + 1,
                            zeroStileCount = base.zeroStileCount + 1,
                        )
                        FallbackKind.NegativeSpacing -> base.copy(
                            fallbackCount = base.fallbackCount + 1,
                            negativeSpacingCount = base.negativeSpacingCount + 1,
                        )
                        FallbackKind.AllNan -> base.copy(
                            fallbackCount = base.fallbackCount + 1,
                            allNanCount = base.allNanCount + 1,
                        )
                        FallbackKind.Oversize -> base.copy(
                            fallbackCount = base.fallbackCount + 1,
                            oversizeCount = base.oversizeCount + 1,
                        )
                        FallbackKind.Undersize -> base.copy(
                            fallbackCount = base.fallbackCount + 1,
                            undersizeCount = base.undersizeCount + 1,
                        )
                    }
                }
            }
        }

        /** 兜底率：无判定时记 0，避免除零。 */
        fun fallbackRate(stats: BlankStats): Double {
            if (stats.inspections == 0L) {
                return 0.0
            }
            return stats.fallbackCount.toDouble() / stats.inspections.toDouble()
        }

        /** 可恢复占兜底比：无兜底件时记 0，避免除零。 */
        fun recoverableRate(stats: BlankStats): Double {
            if (stats.fallbackCount == 0L) {
                return 0.0
            }
            return stats.recoverableCount.toDouble() / stats.fallbackCount.toDouble()
        }
    }
}
