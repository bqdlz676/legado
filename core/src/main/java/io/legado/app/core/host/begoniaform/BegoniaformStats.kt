package io.legado.app.core.host.begoniaform

/**
 * 瓣式批量统计只读快照：按四态计数，另汇总减瓣条数与瓣角均值。
 * 纯整数；均值除法先判零，空样本恒为 0。
 */
data class BegoniaformStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val reduceCount: Int = 0,
    val angleSum: Int = 0,
) {

    /** 平均每瓣角（百分度）；无样本时为 0，不做浮点。 */
    fun averageAngle(): Int = if (total == 0) 0 else angleSum / total

    /** 只读打点快照，键名稳定。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "reduceCount" to reduceCount,
        "averageAngle" to averageAngle(),
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成跑过一趟但无收口。 */
        val Empty: BegoniaformStats = BegoniaformStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class BegoniaformStatsFunnel {

    /** 遍历全部瓣式状态，按子型分支计数。 */
    fun tally(items: List<FormState>): BegoniaformStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var reduce = 0
        var angleSum = 0
        for (item in items) {
            total += 1
            when (item) {
                is FormState.Ready -> {
                    ready += 1
                    angleSum += item.model.anglePerPetal
                    if (item.model.reduceNeeded) reduce += 1
                }
                is FormState.Degraded -> {
                    degraded += 1
                    angleSum += item.model.anglePerPetal
                    if (item.model.reduceNeeded) reduce += 1
                }
                is FormState.Empty -> empty += 1
                is FormState.Failed -> failed += 1
            }
        }
        return BegoniaformStats(total, ready, degraded, empty, failed, reduce, angleSum)
    }
}
