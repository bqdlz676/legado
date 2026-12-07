package io.legado.app.core.host.inkpadblank

/**
 * 空态兜底批量统计：总条数、正常条数、降级条数与六类场景分布。
 * 统计层只读兜底结果，不回改归类逻辑，重复汇总幂等。
 */
class InkpadblankStats {

    /** 批量报告：总条数、正常条数、降级条数、场景分布（场景码到条数）。 */
    data class InkpadBlankStatsReport(
        val sampleCount: Int,
        val okCount: Int,
        val degradedCount: Int,
        val scenarioDistribution: Map<Int, Int>
    )

    /** 空报告定标：空列表时计数归零、分布为空表，上层取键不抛空指针。 */
    private fun emptyReport(): InkpadBlankStatsReport {
        return InkpadBlankStatsReport(
            sampleCount = 0,
            okCount = 0,
            degradedCount = 0,
            scenarioDistribution = emptyMap()
        )
    }

    /** 主汇总入口：按场景码分桶，降级标记与场景码保持一致计数。 */
    fun summarize(results: List<InkpadBlankResult>): InkpadBlankStatsReport {
        if (results.isEmpty()) {
            return emptyReport()
        }
        val distribution = results.groupBy { it.scenario }.mapValues { it.value.size }
        val okCount = results.count { it.scenario == InkpadBlankCode.OK }
        val degradedCount = results.count { it.degraded }
        return InkpadBlankStatsReport(
            sampleCount = results.size,
            okCount = okCount,
            degradedCount = degradedCount,
            scenarioDistribution = distribution
        )
    }

    /** 单场景计数：按场景码取桶内条数；无该场景返回 0。 */
    fun countOf(results: List<InkpadBlankResult>, scenario: Int): Int {
        return results.count { it.scenario == scenario }
    }

    /** 降级占比：降级条数除以总条数；空列表返回 0.0，避免除零。 */
    fun degradedRatio(results: List<InkpadBlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.degraded }.toDouble() / results.size
    }

    /** 正常占比：正常条数除以总条数；与降级占比互补，空列表返 0.0。 */
    fun okRatio(results: List<InkpadBlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.scenario == InkpadBlankCode.OK }.toDouble() / results.size
    }

    /** 空态清单：把所有降级结果挑出，供上层逐条展示兜底原因。 */
    fun degradedResults(results: List<InkpadBlankResult>): List<InkpadBlankResult> {
        return results.filter { it.degraded }
    }

    /** 降级场景标签序列：去重后按固定顺序导出，供图例铺排六类空态。 */
    fun degradedLabels(results: List<InkpadBlankResult>): List<String> {
        return results.filter { it.degraded }
            .map { it.scenarioLabel }
            .distinct()
    }

    /** 字段完整性核对：兜底结果不允许出现 null 字段；本层数据类已定标，这里复核文案非空。 */
    fun fieldsComplete(results: List<InkpadBlankResult>): Boolean {
        return results.all {
            it.scenarioLabel.isNotEmpty() && it.message.isNotEmpty()
        }
    }

    /** 幂等校验：同一组结果汇总两次报告相等；统计层无可变内部状态。 */
    fun idempotent(results: List<InkpadBlankResult>): Boolean {
        return summarize(results) == summarize(results)
    }
}
