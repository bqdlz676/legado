package io.legado.app.core.text.layout.whitespace

import kotlin.math.max

/**
 * 留白呼吸一轮的计数快照：各类标记次数、总扩收量、守恒残差、最大单单元调整量。
 * 只读聚合；空样本给全零，不拿空表除。
 */
data class BreathStats(
    val unitCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val emptyCount: Int,
    val shortfallCount: Int,
    val remainderMovedCount: Int,
    val unbalancedCount: Int,
    val totalExpandPx: Double,
    val totalCompressPx: Double,
    val balanceResidualPx: Double,
    val maxAdjustPx: Double,
) {
    companion object {

        /**
         * 单趟汇总评分、预算、分配三层结果；不复制单元表，只累加计数器。
         *
         * @param units 入参单元表。
         * @param score 评分结果。
         * @param budget 预算结果。
         * @param allocate 分配结果。
         */
        fun summarize(
            units: List<BreathUnit>,
            score: BreathScoreResult,
            budget: BudgetResult,
            allocate: AllocateResult,
        ): BreathStats {
            val invalid = units.count { it.invalid }
            val clamped = units.count { it.clamped } + if (score.clamped) 1 else 0
            val empty = if (score.empty) 1 else 0
            val shortfall = if (budget.shortfall) 1 else 0
            val remainder = allocate.allocations.count { it.remainderMoved }
            val unbalanced = if (allocate.unbalanced) 1 else 0

            val maxAdjust = allocate.allocations.maxOfOrNull {
                max(it.expandPx, it.compressPx)
            } ?: 0.0

            return BreathStats(
                unitCount = units.size,
                invalidCount = invalid,
                clampedCount = clamped,
                emptyCount = empty,
                shortfallCount = shortfall,
                remainderMovedCount = remainder,
                unbalancedCount = unbalanced,
                totalExpandPx = allocate.totalExpandPx,
                totalCompressPx = allocate.totalCompressPx,
                balanceResidualPx = allocate.balanceResidualPx,
                maxAdjustPx = maxAdjust,
            )
        }
    }
}
