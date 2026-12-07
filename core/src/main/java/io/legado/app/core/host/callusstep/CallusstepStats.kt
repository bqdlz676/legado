package io.legado.app.core.host.callusstep

/**
 * 笔力五阶批量统计：落阶计数、主导阶、平均排名、边界落阶数与失败条数。
 * 统计层只读结果列表，不修改裁决状态，保证重复汇总幂等。
 */
class CallusstepStats {

    /** 批量报告：总条数、成功条数、失败条数、各阶计数、主导阶文案、平均排名、边界条数。 */
    data class CallusStepStatsReport(
        val sampleCount: Int,
        val okCount: Int,
        val errorCount: Int,
        val stageDistribution: Map<String, Int>,
        val dominantStage: String,
        val averageRank: Double,
        val boundaryCount: Int
    )

    /** 空报告定标：空列表时计数归零、主导阶留空文案，避免上层取空键。 */
    private fun emptyReport(): CallusStepStatsReport {
        return CallusStepStatsReport(
            sampleCount = 0,
            okCount = 0,
            errorCount = 0,
            stageDistribution = emptyMap(),
            dominantStage = "未定档",
            averageRank = 0.0,
            boundaryCount = 0
        )
    }

    /** 主汇总入口：成功样本才参与阶分布与排名均值，失败样本只计入错误条数。 */
    fun summarize(results: List<CallusStepResult>): CallusStepStatsReport {
        if (results.isEmpty()) {
            return emptyReport()
        }
        val ok = results.filter { it.errorCode == CallusStepCode.OK }
        val distribution = ok.groupBy { it.stageLabel }.mapValues { it.value.size }
        val dominant = distribution.maxByOrNull { it.value }?.key ?: "未定档"
        val averageRank = if (ok.isEmpty()) 0.0 else ok.map { it.rank }.average()
        val boundaryCount = ok.count { it.onBoundary }
        val errorCount = results.count { it.errorCode != CallusStepCode.OK }
        return CallusStepStatsReport(
            sampleCount = results.size,
            okCount = ok.size,
            errorCount = errorCount,
            stageDistribution = distribution,
            dominantStage = dominant,
            averageRank = averageRank,
            boundaryCount = boundaryCount
        )
    }

    /** 单阶计数：按阶文案取桶内条数；无此阶返回 0，不抛空指针。 */
    fun countOf(results: List<CallusStepResult>, stageLabel: String): Int {
        return results.count { it.errorCode == CallusStepCode.OK && it.stageLabel == stageLabel }
    }

    /** 失败占比：失败条数除以总条数；空列表返回 0.0，避免除零。 */
    fun errorRatio(results: List<CallusStepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val errorCount = results.count { it.errorCode != CallusStepCode.OK }
        return errorCount.toDouble() / results.size
    }

    /** 成功占比：成功条数除以总条数；与失败占比互补，空列表返 0.0。 */
    fun okRatio(results: List<CallusStepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val okCount = results.count { it.errorCode == CallusStepCode.OK }
        return okCount.toDouble() / results.size
    }

    /** 边界落阶占比：边界条数除以成功条数；无成功样本返回 0.0。 */
    fun boundaryRatio(results: List<CallusStepResult>): Double {
        val ok = results.filter { it.errorCode == CallusStepCode.OK }
        if (ok.isEmpty()) {
            return 0.0
        }
        return ok.count { it.onBoundary }.toDouble() / ok.size
    }

    /** 最重阶：成功样本中排名最高的阶；无成功样本返未定档文案。 */
    fun heaviestStage(results: List<CallusStepResult>): String {
        val ok = results.filter { it.errorCode == CallusStepCode.OK }
        return ok.maxByOrNull { it.rank }?.stageLabel ?: "未定档"
    }

    /** 最轻阶：成功样本中排名最低的阶；无成功样本返未定档文案。 */
    fun lightestStage(results: List<CallusStepResult>): String {
        val ok = results.filter { it.errorCode == CallusStepCode.OK }
        return ok.minByOrNull { it.rank }?.stageLabel ?: "未定档"
    }

    /** 阶序计数表：按从重到轻固定顺序导出五阶桶，空阶补 0，便于图表按序铺排。 */
    fun orderedCounts(results: List<CallusStepResult>): List<Pair<String, Int>> {
        val ok = results.filter { it.errorCode == CallusStepCode.OK }
        return CallusStepTable.ordered().map { stage ->
            stage.label to ok.count { it.stageLabel == stage.label }
        }
    }

    /** 幂等校验：同一组结果汇总两次报告相等；统计层无可变内部状态。 */
    fun idempotent(results: List<CallusStepResult>): Boolean {
        return summarize(results) == summarize(results)
    }
}
