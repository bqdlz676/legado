package io.legado.app.core.host.crazingblank

/**
 * 兜底批量统计。
 * 按六类情形计数与占比，另记有效条目、兜底条目、已收敛条目、触发维度总数与平均折减比。
 */
data class BlankStats(
    val totalCount: Int,
    val okCount: Int,
    val fallbackCount: Int,
    val recoveredCount: Int,
    val triggerTotal: Int,
    val avgClampRatio: Double,
    val recoveryRate: Double,
    val avgSeverity: Double,
    val kindCounts: Map<Int, Int>,
    val kindRatios: Map<Int, Double>,
    val severityCounts: Map<Int, Int>
) {
    companion object {
        /** 空批次兜底：全部归零，避免空列表分组得到空映射。 */
        fun empty(): BlankStats = BlankStats(
            totalCount = 0,
            okCount = 0,
            fallbackCount = 0,
            recoveredCount = 0,
            triggerTotal = 0,
            avgClampRatio = 0.0,
            recoveryRate = 0.0,
            avgSeverity = 0.0,
            kindCounts = emptyMap(),
            kindRatios = emptyMap(),
            severityCounts = emptyMap()
        )

        /**
         * 汇总一批兜底结果。
         * 有效条目计入 okCount；兜底条目按 kind.code 分组计数并算占比；
         * recovered 为 true 的条目计入 recoveredCount；触发维度数逐条累加。
         */
        fun compute(results: List<BlankResult>): BlankStats {
            if (results.isEmpty()) {
                return empty()
            }
            val ok = results.count { it.kind == BlankKind.OK }
            val fallback = results.size - ok
            val recovered = results.count { it.recovered }
            val triggerTotal = results.sumOf { it.triggerCount }
            val avgClampRatio = results.map { it.clampRatio }.average()
            val counts = results.groupingBy { it.kind.code }.eachCount()
            val ratios = counts.mapValues { (_, c) -> c.toDouble() / results.size }
            val severityCounts = results.groupingBy { it.severity }.eachCount()
            val avgSeverity = results.map { it.severity }.average()
            val recoveryRate = recovered.toDouble() / results.size
            return BlankStats(
                totalCount = results.size,
                okCount = ok,
                fallbackCount = fallback,
                recoveredCount = recovered,
                triggerTotal = triggerTotal,
                avgClampRatio = avgClampRatio,
                recoveryRate = recoveryRate,
                avgSeverity = avgSeverity,
                kindCounts = counts,
                kindRatios = ratios,
                severityCounts = severityCounts
            )
        }
    }
}
