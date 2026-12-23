package io.legado.app.core.host.begoniaweight

/**
 * 压重批量统计只读快照：按四态计数，另汇总压穿条数与凸高均值。
 * 纯整数；均值除法先判零，空样本恒为 0。
 */
data class BegoniaweightStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val punctureCount: Int = 0,
    val reliefSum: Int = 0,
) {

    /** 平均凸高（毫米）；无样本时为 0，不做浮点。 */
    fun averageRelief(): Int = if (total == 0) 0 else reliefSum / total

    /** 只读打点快照，键名稳定。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "punctureCount" to punctureCount,
        "averageRelief" to averageRelief(),
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: BegoniaweightStats = BegoniaweightStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class BegoniaweightStatsFunnel {

    /** 遍历全部压重状态，按子型分支计数。 */
    fun tally(items: List<WeightState>): BegoniaweightStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var puncture = 0
        var reliefSum = 0
        for (item in items) {
            total += 1
            when (item) {
                is WeightState.Ready -> {
                    ready += 1
                    reliefSum += item.model.reliefHeight
                }
                is WeightState.Degraded -> {
                    degraded += 1
                    reliefSum += item.model.reliefHeight
                    puncture += 1
                }
                is WeightState.Empty -> empty += 1
                is WeightState.Failed -> failed += 1
            }
        }
        return BegoniaweightStats(total, ready, degraded, empty, failed, puncture, reliefSum)
    }
}
