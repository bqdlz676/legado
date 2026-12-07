package io.legado.app.core.host.orchisweight

/**
 * 兰纹权重批量统计只读快照：按四态计数，另汇总两套口径条数与全零权重次数。
 * 纯整数计数；本类不参与状态判定，只做观测打点。
 */
data class OrchisWeightStats(
    val total: Int = 0,
    val ready: Int = 0,
    val degraded: Int = 0,
    val empty: Int = 0,
    val failed: Int = 0,
    val areaSchemeCount: Int = 0,
    val repeatSchemeCount: Int = 0,
    val zeroWeightCount: Int = 0,
) {

    /** 只读打点快照：键名稳定，供后续接线观测。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "areaSchemeCount" to areaSchemeCount,
        "repeatSchemeCount" to repeatSchemeCount,
        "zeroWeightCount" to zeroWeightCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OrchisWeightStats = OrchisWeightStats()
    }
}

/** 统计汇流器：逐态累加，不引入空集合兜底。 */
class OrchisWeightStatsFunnel {

    /** 遍历全部权重状态，按子型分支计数并归集口径与退化原因。 */
    fun tally(items: List<WeightState>): OrchisWeightStats {
        var total = 0
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var areaScheme = 0
        var repeatScheme = 0
        var zeroWeight = 0
        for (item in items) {
            total += 1
            when (item) {
                is WeightState.Ready -> {
                    ready += 1
                    areaScheme += schemeCount(item.model.scheme, WeightScheme.BY_AREA)
                    repeatScheme += schemeCount(item.model.scheme, WeightScheme.BY_REPEAT)
                }
                is WeightState.Degraded -> {
                    degraded += 1
                    areaScheme += schemeCount(item.model.scheme, WeightScheme.BY_AREA)
                    repeatScheme += schemeCount(item.model.scheme, WeightScheme.BY_REPEAT)
                    if (item.reason == "all_weights_zero") zeroWeight += 1
                }
                is WeightState.Empty -> empty += 1
                is WeightState.Failed -> failed += 1
            }
        }
        return OrchisWeightStats(
            total,
            ready,
            degraded,
            empty,
            failed,
            areaScheme,
            repeatScheme,
            zeroWeight,
        )
    }

    private fun schemeCount(actual: WeightScheme, target: WeightScheme): Int =
        if (actual == target) 1 else 0
}
