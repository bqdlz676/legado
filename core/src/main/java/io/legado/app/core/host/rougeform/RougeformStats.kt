package io.legado.app.core.host.rougeform

/**
 * 形制推算的画像统计：只汇总已落结果，不改写单条模型，也不补算缺失几何量。
 * 适用条件：上层需要一批妆器的平均 / 最小单格容积、余隙总量、器形分布与错误码分布时调用。
 */
data class RougeformStats(
    val total: Int,
    val ready: Int,
    val failed: Int,
    val avgCellVolume: Double,
    val minCellVolume: Double,
    val maxFillRatio: Double,
    val residualTotal: Double,
    val overflowCount: Int,
    val shapeCounts: Map<RougeShape, Int>,
    val errorCodes: Map<RougeformCode, Int>,
    val healthy: Boolean
) {
    companion object {
        /** 空画像：无数据时直接持有，字段全零 / 空表，不出 null。 */
        val Empty = RougeformStats(
            total = 0,
            ready = 0,
            failed = 0,
            avgCellVolume = 0.0,
            minCellVolume = 0.0,
            maxFillRatio = 0.0,
            residualTotal = 0.0,
            overflowCount = 0,
            shapeCounts = emptyMap(),
            errorCodes = emptyMap(),
            healthy = false
        )

        /**
         * 由一批模型汇总画像。
         * 平均 / 最小单格容积只对 Ready 条取：失败条目的容积已归零，混入会拉低均值；
         * 最高填充率与余隙总量同样只看 Ready 条，失败条目的兜底 0 不参与比较。
         */
        fun snapshot(models: List<RougeformModel>): RougeformStats {
            if (models.isEmpty()) {
                return Empty
            }
            val readyList = models.filter { it.stage == RougeformStage.Ready }
            val failedList = models.filter { it.stage == RougeformStage.Failed }
            val avgCell = if (readyList.isEmpty()) {
                0.0
            } else {
                readyList.map { it.cellVolume }.average()
            }
            val minCell = readyList.map { it.cellVolume }.minOrNull() ?: 0.0
            val maxRatio = readyList.map { it.fillRatio }.maxOrNull() ?: 0.0
            val residualTotal = readyList.sumOf { it.residual }
            val overflowCount = failedList.count { it.code == RougeformCode.FillOverflow }
            val shapeCounts = readyList.groupingBy { it.shape }.eachCount()
            val codeCount = failedList.groupingBy { it.code }.eachCount()
            return RougeformStats(
                total = models.size,
                ready = readyList.size,
                failed = failedList.size,
                avgCellVolume = avgCell,
                minCellVolume = minCell,
                maxFillRatio = maxRatio,
                residualTotal = residualTotal,
                overflowCount = overflowCount,
                shapeCounts = shapeCounts,
                errorCodes = codeCount,
                healthy = readyList.isNotEmpty() && failedList.isEmpty()
            )
        }
    }
}
