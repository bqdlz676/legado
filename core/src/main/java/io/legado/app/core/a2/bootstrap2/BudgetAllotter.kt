package io.legado.app.core.a2.bootstrap2

/**
 * 单个阶段的预算回执：阶段 id、分到的毫秒数、是否被降级、权重占比。
 *
 * 为什么降级标记随回执带出：编排层要按标记决定是否给卡住阶段留重试余量；只回一个
 * 毫秒数会把「正常分配」与「被砍半降级」混在一起，事后无法对账。
 *
 * @param phaseId 阶段标识，与 [PhaseDef.id] 对应
 * @param allocatedMs 分到的超时预算（毫秒）；降级阶段为砍半后的值
 * @param degraded 本阶段是否被降级（卡住砍半或脏预算兜底）
 * @param share 权重占比 0..1；无有效权重时按均分记账
 */
data class PhaseBudget(
    val phaseId: String,
    val allocatedMs: Long,
    val degraded: Boolean,
    val share: Double,
)

/**
 * 预算分配与降级件（辅助支路）：按权重摊总超时预算，卡住阶段砍半；门面收口分配口径。
 *
 * 为什么预算独立成件：排序核心件只认依赖拓扑，预算要在权重脏值、总额边界、卡住砍半
 * 三种情形下另算；挂在排序件上会让拓扑规则被预算细节稀释。
 */
object BudgetAllotter {

    /** 中性权重：脏权重阶段按 1 份参与分摊，不被排除出序列。 */
    private const val NEUTRAL_WEIGHT: Int = 1

    /**
     * 按权重摊分总预算；总额非正或阶段表为空时走兜底口径，不抛异常。
     *
     * 权重负值按中性权重记账；占比 = 有效权重 / 权重和，预算按整数毫秒切分，余数
     * 留在末位阶段不重复分摊。
     */
    fun allot(totalBudgetMs: Long, defs: List<PhaseDef>): List<PhaseBudget> {
        if (defs.isEmpty()) return emptyList()
        if (totalBudgetMs <= 0L) {
            return defs.map { def ->
                PhaseBudget(
                    phaseId = def.id,
                    allocatedMs = 0L,
                    degraded = true,
                    share = 0.0,
                )
            }
        }

        val weights = defs.map { effectiveWeight(it.weight) }
        val totalWeight = weights.sum().coerceAtLeast(NEUTRAL_WEIGHT)
        var remainder = totalBudgetMs
        val result = defs.mapIndexed { index, def ->
            val weight = weights[index]
            val share = weight.toDouble() / totalWeight.toDouble()
            val part = if (index == defs.lastIndex) {
                remainder
            } else {
                val slice = (totalBudgetMs * weight.toLong()) / totalWeight.toLong()
                remainder -= slice
                slice
            }
            PhaseBudget(
                phaseId = def.id,
                allocatedMs = part,
                degraded = def.budgetMs < 0L,
                share = share,
            )
        }
        return result
    }

    /**
     * 卡住阶段降级：目标阶段预算砍半（不低于 0），标 degraded；其余阶段保持原值。
     *
     * 目标 id 不在预算表内时原样返回，不猜阶段、不补预算。
     */
    fun degrade(stuckId: String, budgets: List<PhaseBudget>): List<PhaseBudget> {
        if (budgets.none { it.phaseId == stuckId }) return budgets
        return budgets.map { budget ->
            if (budget.phaseId != stuckId) return@map budget
            val halved = (budget.allocatedMs / 2).coerceAtLeast(0L)
            budget.copy(allocatedMs = halved, degraded = true)
        }
    }

    /** 权重归一：非正权重取中性权重，保证分摊分母不为零、脏值不除零。 */
    private fun effectiveWeight(weight: Int): Int =
        if (weight > 0) weight else NEUTRAL_WEIGHT
}
