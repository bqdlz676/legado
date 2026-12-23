package io.legado.app.core.host.begoniastep

/**
 * 枝层批量统计只读快照：按四态计数，另汇总减花条数与层高均值。
 * 纯整数；均值除法先判零，空样本恒为 0。
 */
data class BegoniastepStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val reduceCount: Int = 0,
    val layerSum: Int = 0,
) {

    /** 平均层高（毫米）；无样本时为 0，不做浮点。 */
    fun averageLayer(): Int = if (total == 0) 0 else layerSum / total

    /** 只读打点快照，键名稳定。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "reduceCount" to reduceCount,
        "averageLayer" to averageLayer(),
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: BegoniastepStats = BegoniastepStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class BegoniastepStatsFunnel {

    /** 遍历全部枝层状态，按子型分支计数。 */
    fun tally(items: List<StepState>): BegoniastepStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var reduce = 0
        var layerSum = 0
        for (item in items) {
            total += 1
            when (item) {
                is StepState.Ready -> {
                    ready += 1
                    layerSum += item.model.layerHeight
                    if (item.model.reduceNeeded) reduce += 1
                }
                is StepState.Degraded -> {
                    degraded += 1
                    layerSum += item.model.layerHeight
                    if (item.model.reduceNeeded) reduce += 1
                }
                is StepState.Empty -> empty += 1
                is StepState.Failed -> failed += 1
            }
        }
        return BegoniastepStats(total, ready, degraded, empty, failed, reduce, layerSum)
    }
}
