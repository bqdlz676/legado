package io.legado.app.core.host.patinaweight

/**
 * 排序批次统计结果。
 * 贡献占比按合法样汇总；非法样零分不计入贡献，避免拉低反射/年代份额。
 */
data class SampleWeightStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val schemeName: String,
    val refWeight: Double,
    val eraWeight: Double,
    val avgScore: Double,
    val sumRefContrib: Double,
    val sumEraContrib: Double,
    val refShare: Double,
    val eraShare: Double,
    val bandDistribution: Map<String, Int>,
    val invalidReasons: Map<String, Int>,
    val top1Id: String
)

/** 批次汇总器：纯函数聚合，不持有跨批次状态。 */
class SampleWeightStatsAggregator {

    /** 汇总入口：空列表返回零值统计，top1 给空串兜底。 */
    fun summarize(models: List<SampleWeightModel>): SampleWeightStats {
        if (models.isEmpty()) return zeroStats()
        val valid = models.filter { it.isValid }
        val invalid = models.filter { !it.isValid }

        val avgScore = if (valid.isEmpty()) 0.0 else valid.map { it.totalScore }.average()
        val sumRef = valid.sumOf { it.refContrib }
        val sumEra = valid.sumOf { it.eraContrib }
        val totalContrib = sumRef + sumEra
        // 贡献占比：总贡献为 0 时两份额都记 0，避免除零得到 NaN。
        val refShare = if (totalContrib > 0.0) sumRef / totalContrib else 0.0
        val eraShare = if (totalContrib > 0.0) sumEra / totalContrib else 0.0
        // top1：名次为 1 的合法样；缺失时取分数最高者兜底。
        val top1 = valid.firstOrNull { it.rank == 1 } ?: valid.maxByOrNull { it.totalScore }
        val scheme = valid.firstOrNull()?.let { it.schemeName } ?: WeightScheme.PRESERVE_FIRST.schemeName
        val refW = valid.firstOrNull()?.refWeight ?: WeightScheme.PRESERVE_FIRST.refWeight
        val eraW = valid.firstOrNull()?.eraWeight ?: WeightScheme.PRESERVE_FIRST.eraWeight
        // 档位分布：高/中/低三档计数；错误原因按非法样聚合，定位入参问题集中点。
        val bandDist = valid.groupBy { it.band }.mapValues { it.value.size }
        val reasons = invalid.groupBy { it.code.reason }.mapValues { it.value.size }

        return SampleWeightStats(
            total = models.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            schemeName = scheme,
            refWeight = refW,
            eraWeight = eraW,
            avgScore = avgScore,
            sumRefContrib = sumRef,
            sumEraContrib = sumEra,
            refShare = refShare,
            eraShare = eraShare,
            bandDistribution = bandDist,
            invalidReasons = reasons,
            top1Id = top1?.id ?: ""
        )
    }

    /** 方案倾向：反射份额大于年代份额记“偏保存”，反之记“偏年代”，持平记“均衡”。 */
    fun schemeBias(stats: SampleWeightStats): String {
        if (stats.validCount == 0) return "无有效样"
        return when {
            stats.refShare > stats.eraShare + 1e-9 -> "偏保存"
            stats.eraShare > stats.refShare + 1e-9 -> "偏年代"
            else -> "均衡"
        }
    }

    /** 零值统计：数值清零、份额 0、top1 空串。 */
    private fun zeroStats(): SampleWeightStats {
        return SampleWeightStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            schemeName = WeightScheme.PRESERVE_FIRST.schemeName,
            refWeight = WeightScheme.PRESERVE_FIRST.refWeight,
            eraWeight = WeightScheme.PRESERVE_FIRST.eraWeight,
            avgScore = 0.0,
            sumRefContrib = 0.0,
            sumEraContrib = 0.0,
            refShare = 0.0,
            eraShare = 0.0,
            bandDistribution = emptyMap(),
            invalidReasons = emptyMap(),
            top1Id = ""
        )
    }
}
