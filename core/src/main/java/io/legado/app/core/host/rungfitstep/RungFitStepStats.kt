package io.legado.app.core.host.rungfitstep

/**
 * 榫踏分阶累计统计（RungFitStepStats）。
 *
 * 值对象：不持有宿主引用，不手写 copy/equals/hashCode。
 * 四档计数分别累计，失败件不计入任何一档，只进失败计数；
 * 绑扎道数与榫深总量只累加已落阶件，便于排产备篾、备料。
 */
data class StepStats(

    /** 累计落阶次数（含失败）。 */
    val assignments: Long,

    /** 细梃件数。 */
    val slimCount: Long,

    /** 中档件数。 */
    val mediumCount: Long,

    /** 粗壮档件数。 */
    val stoutCount: Long,

    /** 重梃档件数。 */
    val heavyCount: Long,

    /** 失败次数。 */
    val failCount: Long,

    /** 累计绑扎道数（仅落阶件）。 */
    val totalLashingTurns: Long,

    /** 累计榫深（毫米，仅落阶件）。 */
    val totalMortiseDepthMm: Double,

    /** 累计工序工时（分钟，仅落阶件）。 */
    val totalStageMinutes: Long,

    /** 累计剩余工时（分钟，仅落阶件，按判定时点口径）。 */
    val totalRemainingMinutes: Long,

    /** 粗壮及以上档件数（Stout + Heavy）。 */
    val heavyBandCount: Long,
) {

    /** 快照：返回自身只读视图。 */
    fun snapshot(): StepStats = this

    companion object {

        /** 空统计：冷启动与兜底场景取用。 */
        val Empty: StepStats = StepStats(0, 0, 0, 0, 0, 0, 0, 0.0, 0, 0, 0)

        /** 累加一次落阶状态；档计数与失败计数互斥，同一状态只进一处。 */
        fun accumulate(prev: StepStats, state: StepState): StepStats {
            when (state) {
                is StepState.Failed -> {
                    return StepStats(
                        assignments = prev.assignments + 1,
                        slimCount = prev.slimCount,
                        mediumCount = prev.mediumCount,
                        stoutCount = prev.stoutCount,
                        heavyCount = prev.heavyCount,
                        failCount = prev.failCount + 1,
                        totalLashingTurns = prev.totalLashingTurns,
                        totalMortiseDepthMm = prev.totalMortiseDepthMm,
                        totalStageMinutes = prev.totalStageMinutes,
                        totalRemainingMinutes = prev.totalRemainingMinutes,
                        heavyBandCount = prev.heavyBandCount,
                    )
                }
                is StepState.Assigned -> {
                    val spec = state.spec
                    val heavyDelta = if (spec.bandRank >= 2) 1L else 0L
                    val base = prev.copy(
                        assignments = prev.assignments + 1,
                        totalLashingTurns = prev.totalLashingTurns + spec.lashingTurns.toLong(),
                        totalMortiseDepthMm = prev.totalMortiseDepthMm + spec.mortiseDepthMm,
                        totalStageMinutes = prev.totalStageMinutes + spec.stageDurationMin.toLong(),
                        totalRemainingMinutes = prev.totalRemainingMinutes + spec.remainingMinutes.toLong(),
                        heavyBandCount = prev.heavyBandCount + heavyDelta,
                    )
                    return when (spec.band) {
                        Band.Slim -> base.copy(slimCount = base.slimCount + 1)
                        Band.Medium -> base.copy(mediumCount = base.mediumCount + 1)
                        Band.Stout -> base.copy(stoutCount = base.stoutCount + 1)
                        Band.Heavy -> base.copy(heavyCount = base.heavyCount + 1)
                    }
                }
                StepState.Idle -> {
                    // 未开工不累计，避免空转计入落阶次数。
                    return prev
                }
            }
        }

        /** 已落阶件数：四档之和，供台账核对档计数是否全覆盖。 */
        fun placedCount(stats: StepStats): Long {
            return stats.slimCount + stats.mediumCount + stats.stoutCount + stats.heavyCount
        }

        /** 落阶成功率：无评估时记 0，避免除零。 */
        fun successRate(stats: StepStats): Double {
            if (stats.assignments == 0L) {
                return 0.0
            }
            return placedCount(stats).toDouble() / stats.assignments.toDouble()
        }

        /** 单件平均绑扎道数：无落阶件时记 0，避免除零。 */
        fun averageLashingTurns(stats: StepStats): Double {
            val placed = placedCount(stats)
            if (placed == 0L) {
                return 0.0
            }
            return stats.totalLashingTurns.toDouble() / placed.toDouble()
        }

        /** 单件平均剩余工时：无落阶件时记 0，避免除零。 */
        fun averageRemainingMinutes(stats: StepStats): Double {
            val placed = placedCount(stats)
            if (placed == 0L) {
                return 0.0
            }
            return stats.totalRemainingMinutes.toDouble() / placed.toDouble()
        }

        /** 粗壮及以上档占比：无落阶件时记 0，避免除零。 */
        fun heavyBandRate(stats: StepStats): Double {
            val placed = placedCount(stats)
            if (placed == 0L) {
                return 0.0
            }
            return stats.heavyBandCount.toDouble() / placed.toDouble()
        }

        /** 单件平均榫深（毫米）：无落阶件时记 0，避免除零。 */
        fun averageMortiseDepth(stats: StepStats): Double {
            val placed = placedCount(stats)
            if (placed == 0L) {
                return 0.0
            }
            return stats.totalMortiseDepthMm / placed.toDouble()
        }
    }
}
