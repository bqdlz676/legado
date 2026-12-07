package io.legado.app.core.host.bronzemirrorform

/**
 * 镜形批次统计结果。
 * 为什么非法样单独计数：非法样计算字段被置零，混入均值会拉低焦比与面积，造成误判；
 * 适用条件：对一批 MirrorFormModel 做汇总，空列表返回零值统计而非 null。
 */
data class MirrorFormStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgFNumber: Double,
    val medianFNumber: Double,
    val maxDeformation: Double,
    val minDeformation: Double,
    val totalEffectiveArea: Double,
    val bestIntegrity: Double,
    val verdictDistribution: Map<String, Int>,
    val invalidCodes: Map<String, Int>
)

/** 批次汇总器：纯函数式聚合，不持有跨批次状态，重复调用结果一致。 */
class MirrorFormStatsAggregator {

    /** 汇总入口：空列表返回零值统计，保证调用方拿到确定对象。 */
    fun summarize(models: List<MirrorFormModel>): MirrorFormStats {
        if (models.isEmpty()) {
            return zeroStats()
        }
        val valid = models.filter { it.isValid }
        val invalid = models.filter { !it.isValid }

        // 均值只在合法样上算：非法样的计算字段被置零，混入会扭曲焦比分布。
        val avgF = if (valid.isEmpty()) 0.0 else valid.map { it.fNumber }.average()
        val medianF = if (valid.isEmpty()) 0.0 else median(valid.map { it.fNumber })
        val maxDef = if (valid.isEmpty()) 0.0 else valid.maxOf { it.deformationRate }
        val minDef = if (valid.isEmpty()) 0.0 else valid.minOf { it.deformationRate }
        val areaSum = valid.sumOf { it.effectiveAreaMm2 }
        val bestInt = if (valid.isEmpty()) 0.0 else valid.maxOf { it.faceIntegrity }

        // 风险等级分布：按等级标签聚合，便于上层看出批次整体偏稳还是偏软。
        val verdictDist = valid.groupBy { it.verdict.label }.mapValues { it.value.size }
        // 错误码频次：按错误原因聚合，便于定位是哪类入参问题集中。
        val codeCount = invalid.groupBy { it.errorCode.reason }.mapValues { it.value.size }

        return MirrorFormStats(
            total = models.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            avgFNumber = avgF,
            medianFNumber = medianF,
            maxDeformation = maxDef,
            minDeformation = minDef,
            totalEffectiveArea = areaSum,
            bestIntegrity = bestInt,
            verdictDistribution = verdictDist,
            invalidCodes = codeCount
        )
    }

    /** 合格率：合法样占比，0..1；空批次记 0，避免除零。 */
    fun acceptanceRate(stats: MirrorFormStats): Double {
        if (stats.total == 0) return 0.0
        return stats.validCount.toDouble() / stats.total
    }

    /** 报废占比：REJECT 等级在合法样中的比例，反映面形与形变的整体风险。 */
    fun rejectRatio(stats: MirrorFormStats): Double {
        val valid = stats.validCount
        if (valid == 0) return 0.0
        val reject = stats.verdictDistribution[FormVerdict.REJECT.label] ?: 0
        return reject.toDouble() / valid
    }

    /** 中位数：排序后取中间值，偶数个取两中点均值；比均值更能抵抗极端焦比干扰。 */
    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 零值统计：所有计数与数值置零，分布为空表，作为空批次的确定兜底。 */
    private fun zeroStats(): MirrorFormStats {
        return MirrorFormStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            avgFNumber = 0.0,
            medianFNumber = 0.0,
            maxDeformation = 0.0,
            minDeformation = 0.0,
            totalEffectiveArea = 0.0,
            bestIntegrity = 0.0,
            verdictDistribution = emptyMap(),
            invalidCodes = emptyMap()
        )
    }
}
