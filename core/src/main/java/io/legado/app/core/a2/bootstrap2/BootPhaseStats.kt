package io.legado.app.core.a2.bootstrap2

/**
 * 启动编排统计只读快照：规划批次数、排定阶段数、环计数、降级数与平均预算；冻结一帧对账。
 *
 * 为什么用不可变快照：排序与预算两路陆续累加，直接暴露可变字段会让上层读到半更新
 * 状态；快照冻结同一批回执，平均预算与各计数口径一致。
 *
 * @param plannedCount 已受理编排批次总数
 * @param orderedCount 成功排定的阶段总数（跨批次累计）
 * @param cycleCount 检出依赖环的批次数
 * @param degradedCount 被降级（砍半或脏预算兜底）的阶段总数
 * @param averageBudgetMs 排定阶段的平均预算毫秒；无阶段为 0，不除零
 */
data class BootPhaseStats(
    val plannedCount: Long,
    val orderedCount: Long,
    val cycleCount: Long,
    val degradedCount: Long,
    val averageBudgetMs: Double,
) {

    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val EMPTY: BootPhaseStats = BootPhaseStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：排序回执、环回执与降级回执就地递增，[snapshot] 冻结一帧上报。
 *
 * 为什么分记录入口：排定阶段带预算进均值，环与降级只计数；合在一个入口会强迫上游
 * 先完成预算分配再上报排序账，启动热页拿不到实时环计数。
 */
class BootPhaseStatsRecorder {

    private var plannedCount = 0L
    private var orderedCount = 0L
    private var cycleCount = 0L
    private var degradedCount = 0L
    private var budgetSum = 0L
    private var budgetSamples = 0L

    /** 受理一批编排：批次计数 +1；排定阶段逐条记预算样本。 */
    fun recordBatch(orderedPhaseCount: Int, budgetMsList: List<Long>) {
        plannedCount++
        orderedCount += if (orderedPhaseCount < 0) 0 else orderedPhaseCount.toLong()
        budgetMsList.forEach { budget ->
            val safe = if (budget < 0L) 0L else budget
            budgetSum += safe
            budgetSamples++
        }
    }

    /** 上报一批检出依赖环的回执：环计数 +1，不进预算均值。 */
    fun recordCycle() {
        cycleCount++
    }

    /** 上报一个被降级阶段：降级计数 +1。 */
    fun recordDegraded() {
        degradedCount++
    }

    /** 冻结当前一帧为只读快照；均值按预算样本摊，无样本回 0.0。 */
    fun snapshot(): BootPhaseStats {
        val average = if (budgetSamples > 0L) {
            budgetSum.toDouble() / budgetSamples.toDouble()
        } else {
            0.0
        }
        return BootPhaseStats(
            plannedCount = plannedCount,
            orderedCount = orderedCount,
            cycleCount = cycleCount,
            degradedCount = degradedCount,
            averageBudgetMs = average,
        )
    }
}
