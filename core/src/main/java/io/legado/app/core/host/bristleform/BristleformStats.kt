package io.legado.app.core.host.bristleform

/**
 * 笔锋形态批量统计：对一组裁决结果求均值、总字数、最弱锋尖、错误分布与档位分布。
 * 统计层只读结果列表做汇总，不回改写入口函数，保证多次汇总幂等。
 */
class BristleformStats {

    /** 批量报告：计数、均值斜率、总字数、最大衰减、成功与失败条数、档位分布计数。 */
    data class BristleformStatsReport(
        val sampleCount: Int,
        val okCount: Int,
        val errorCount: Int,
        val avgSlope: Double,
        val totalChars: Int,
        val avgChars: Double,
        val totalResidualMg: Double,
        val worstDecay: Double,
        val lengthDistribution: Map<String, Int>,
        val wearDistribution: Map<String, Int>
    )

    /** 空报告定标：空列表时所有计数归零、分布为空表，避免上层取空指针。 */
    private fun emptyReport(): BristleformStatsReport {
        return BristleformStatsReport(
            sampleCount = 0,
            okCount = 0,
            errorCount = 0,
            avgSlope = 0.0,
            totalChars = 0,
            avgChars = 0.0,
            totalResidualMg = 0.0,
            worstDecay = 0.0,
            lengthDistribution = emptyMap(),
            wearDistribution = emptyMap()
        )
    }

    /** 按文案标签聚合计数：同名标签归一桶，空结果列表返回空表。 */
    private fun tally(labels: List<String>): Map<String, Int> {
        return labels.groupBy { it }.mapValues { it.value.size }
    }

    /** 主汇总入口：先分成功与失败，均值只在成功样本上求，失败样本不污染斜率口径。 */
    fun summarize(results: List<BristleformResult>): BristleformStatsReport {
        if (results.isEmpty()) {
            return emptyReport()
        }
        val ok = results.filter { it.errorCode == BristleformCode.OK }
        val avgSlope = if (ok.isEmpty()) 0.0 else ok.map { it.inkFlowSlope }.average()
        val totalChars = results.sumOf { it.writableChars }
        val avgChars = if (ok.isEmpty()) 0.0 else ok.map { it.writableChars.toDouble() }.average()
        val totalResidual = results.sumOf { it.residualInkMg }
        val worstDecay = ok.maxOfOrNull { it.tipDecay } ?: 0.0
        val errorCount = results.count { it.errorCode != BristleformCode.OK }
        val lengthDistribution = tally(ok.map { it.lengthLabel })
        val wearDistribution = tally(ok.map { it.wearLabel })
        return BristleformStatsReport(
            sampleCount = results.size,
            okCount = ok.size,
            errorCount = errorCount,
            avgSlope = avgSlope,
            totalChars = totalChars,
            avgChars = avgChars,
            totalResidualMg = totalResidual,
            worstDecay = worstDecay,
            lengthDistribution = lengthDistribution,
            wearDistribution = wearDistribution
        )
    }

    /** 平均斜率的单独取数：供上层只要一条均值时调用；无成功样本时回落 0.0。 */
    fun averageSlope(results: List<BristleformResult>): Double {
        val ok = results.filter { it.errorCode == BristleformCode.OK }
        return if (ok.isEmpty()) 0.0 else ok.map { it.inkFlowSlope }.average()
    }

    /** 可写字数总量：含失败样本的零值一并求和，口径与总条数对齐。 */
    fun totalWritableChars(results: List<BristleformResult>): Int {
        return results.sumOf { it.writableChars }
    }

    /** 长锋条数：按锋长档位文案统计长锋占比，供选笔建议分层。 */
    fun longBrushCount(results: List<BristleformResult>): Int {
        return results.count { it.lengthLabel == "长锋" }
    }

    /** 残墨总量：成功样本的残墨毫克累加，失败样本残墨记零不重复计。 */
    fun totalResidualInk(results: List<BristleformResult>): Double {
        return results.sumOf { it.residualInkMg }
    }

    /** 失败占比：失败条数除以总条数；空列表返回 0.0，避免除零。 */
    fun errorRatio(results: List<BristleformResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val errorCount = results.count { it.errorCode != BristleformCode.OK }
        return errorCount.toDouble() / results.size
    }

    /** 幂等校验：同一组结果汇总两次得到同一份报告；统计层无内部可变状态，天然满足。 */
    fun idempotent(results: List<BristleformResult>): Boolean {
        val first = summarize(results)
        val second = summarize(results)
        return first == second
    }
}
