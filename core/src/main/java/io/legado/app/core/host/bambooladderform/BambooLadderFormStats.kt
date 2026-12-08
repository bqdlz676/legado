package io.legado.app.core.host.bambooladderform

/**
 * 梯身形制累计统计（BambooLadderFormStats）。
 *
 * 只做值对象：不持有宿主引用、不手写 copy/equals/hashCode，比较交给 data class。
 * 累计口径区分成形与失败，踏棍、横档、用料、绑扎总量只统计成形件，失败件不计下料量。
 */
data class FormStats(

    /** 累计评估次数（含失败）。 */
    val evaluations: Long,

    /** 成形次数。 */
    val okCount: Long,

    /** 失败次数。 */
    val failCount: Long,

    /** 累计踏步根数（仅成形件）。 */
    val totalRungs: Long,

    /** 累计横档需量（仅成形件）。 */
    val totalCrossbars: Long,

    /** 累计踏棍用料总长（毫米，仅成形件）。 */
    val totalRungStockMm: Long,

    /** 累计绑扎点数（仅成形件）。 */
    val totalLashingPoints: Long,

    /** 累计梃身备料总长（毫米，仅成形件）。 */
    val totalStileStockMm: Long,

    /** 累计估算用料重量（千克，仅成形件）。 */
    val totalWeightKg: Double,
) {

    /** 快照：返回自身只读副本视图，调用方拿不到可变现场。 */
    fun snapshot(): FormStats = this

    companion object {

        /** 空统计：一切计数归零，供冷启动与兜底场景取用。 */
        val Empty: FormStats = FormStats(0, 0, 0, 0, 0, 0, 0, 0, 0.0)

        /**
         * 累加一次宿主状态。
         * 设计理由：累计逻辑收口在统计件内，宿主只报状态、不混计数口径；
         * 同一状态重复累加不会自动去重，幂等性由调用方控制。
         */
        fun accumulate(prev: FormStats, state: FormState): FormStats {
            val nextEvaluations = prev.evaluations + 1
            when (state) {
                is FormState.Failed -> {
                    return FormStats(
                        evaluations = nextEvaluations,
                        okCount = prev.okCount,
                        failCount = prev.failCount + 1,
                        totalRungs = prev.totalRungs,
                        totalCrossbars = prev.totalCrossbars,
                        totalRungStockMm = prev.totalRungStockMm,
                        totalLashingPoints = prev.totalLashingPoints,
                        totalStileStockMm = prev.totalStileStockMm,
                        totalWeightKg = prev.totalWeightKg,
                    )
                }
                is FormState.Computed -> {
                    val spec = state.spec
                    return FormStats(
                        evaluations = nextEvaluations,
                        okCount = prev.okCount + 1,
                        failCount = prev.failCount,
                        totalRungs = prev.totalRungs + spec.rungCount.toLong(),
                        totalCrossbars = prev.totalCrossbars + spec.crossbarCount.toLong(),
                        totalRungStockMm = prev.totalRungStockMm + spec.rungStockLengthMm.toLong(),
                        totalLashingPoints = prev.totalLashingPoints + spec.lashingPoints.toLong(),
                        totalStileStockMm = prev.totalStileStockMm + spec.stileStockLengthMm.toLong(),
                        totalWeightKg = prev.totalWeightKg + spec.estimatedWeightKg,
                    )
                }
                FormState.Idle -> {
                    // 未开工状态不累计：避免把初始空转误记成一次评估。
                    return prev
                }
            }
        }

        /** 成形率：失败未发生时记 0，避免除零；结果落在 0–1 之间。 */
        fun successRate(stats: FormStats): Double {
            if (stats.evaluations == 0L) {
                return 0.0
            }
            return stats.okCount.toDouble() / stats.evaluations.toDouble()
        }

        /** 单梯平均绑扎点：无成形件时记 0，避免除零。 */
        fun averageLashingPerLadder(stats: FormStats): Double {
            if (stats.okCount == 0L) {
                return 0.0
            }
            return stats.totalLashingPoints.toDouble() / stats.okCount.toDouble()
        }
    }
}
