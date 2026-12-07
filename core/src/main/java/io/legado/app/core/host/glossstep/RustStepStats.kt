package io.legado.app.core.host.glossstep

/**
 * 锈蚀批次统计结果。
 * 非法样不计入等级分布与均值，只在 invalidCount 留痕；
 * 适用条件：对一批 RustStepModel 汇总，空列表返回零值统计而非 null。
 */
data class RustStepStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val levelDistribution: Map<String, Int>,
    val dominantLabel: String,
    val avgDegree: Double,
    val medianDegree: Double,
    val avgLevelIndex: Double,
    val avgSeverity: Double,
    val freshCount: Int,
    val severeCount: Int,
    val biasNote: String,
    val maxIndex: Int,
    val invalidReasons: Map<String, Int>
)

/** 批次汇总器：纯函数聚合，不持有跨批次状态。 */
class RustStepStatsAggregator {

    /** 汇总入口：空批次返回零值统计，保证确定对象。 */
    fun summarize(models: List<RustStepModel>): RustStepStats {
        if (models.isEmpty()) return zeroStats()
        val valid = models.filter { it.isValid }
        val invalid = models.filter { !it.isValid }

        // 等级分布：按标签聚合计数，五级齐全时缺的阶记 0 而不是缺键。
        val distribution = buildDistribution(valid)
        val dominant = dominantLabel(distribution)
        val avg = if (valid.isEmpty()) 0.0 else valid.map { it.degree }.average()
        val median = if (valid.isEmpty()) 0.0 else median(valid.map { it.degree })
        val avgIdx = if (valid.isEmpty()) StepLevel.UNKNOWN.index.toDouble() else valid.map { it.levelIndex }.average()
        val avgSev = if (valid.isEmpty()) 0.0 else valid.map { it.level.severity }.average()
        val fresh = (distribution[StepLevel.NEW.label] ?: 0) + (distribution[StepLevel.MILD.label] ?: 0)
        val severe = (distribution[StepLevel.HEAVY.label] ?: 0) + (distribution[StepLevel.ERODED.label] ?: 0)
        val bias = biasOf(fresh, severe, valid.size)
        val maxIdx = if (valid.isEmpty()) StepLevel.UNKNOWN.index else valid.maxOf { it.levelIndex }
        val reasons = invalid.groupBy { it.code.reason }.mapValues { it.value.size }

        return RustStepStats(
            total = models.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            levelDistribution = distribution,
            dominantLabel = dominant,
            avgDegree = avg,
            medianDegree = median,
            avgLevelIndex = avgIdx,
            avgSeverity = avgSev,
            freshCount = fresh,
            severeCount = severe,
            biasNote = bias,
            maxIndex = maxIdx,
            invalidReasons = reasons
        )
    }

    /** 锈蚀率：合法样中重/蚀两阶占比，代表批次受侵蚀的严重程度。 */
    fun severeRatio(stats: RustStepStats): Double {
        if (stats.validCount == 0) return 0.0
        val heavy = stats.levelDistribution[StepLevel.HEAVY.label] ?: 0
        val eroded = stats.levelDistribution[StepLevel.ERODED.label] ?: 0
        return (heavy + eroded).toDouble() / stats.validCount
    }

    /** 健康率：新/微两阶占比，与严重率互补但不强制相加为 1。 */
    fun healthyRatio(stats: RustStepStats): Double {
        if (stats.validCount == 0) return 0.0
        val fresh = stats.levelDistribution[StepLevel.NEW.label] ?: 0
        val mild = stats.levelDistribution[StepLevel.MILD.label] ?: 0
        return (fresh + mild).toDouble() / stats.validCount
    }

    /** 构造五级分布表：先置零再累加，保证每个等级都有键，上层取值不必判空。 */
    private fun buildDistribution(valid: List<RustStepModel>): Map<String, Int> {
        val base = StepLevel.values().filter { it.isKnown() }.associate { it.label to 0 }
        val counted = valid.groupBy { it.label }.mapValues { it.value.size }
        return base + counted
    }

    /** 主导等级：计数最多的标签；并列时按等级由重到轻取先出现者，避免随机抖动。 */
    private fun dominantLabel(distribution: Map<String, Int>): String {
        if (distribution.isEmpty()) return StepLevel.UNKNOWN.label
        val order = listOf(StepLevel.ERODED.label, StepLevel.HEAVY.label, StepLevel.SPOTTED.label, StepLevel.MILD.label, StepLevel.NEW.label)
        var bestLabel = StepLevel.UNKNOWN.label
        var bestCount = -1
        for (label in order) {
            val count = distribution[label] ?: 0
            if (count > bestCount) {
                bestCount = count
                bestLabel = label
            }
        }
        return bestLabel
    }

    /** 批次倾向：轻样多记“偏轻”，重样多记“偏重”，持平记“居中”，空批次记“无有效样”。 */
    private fun biasOf(fresh: Int, severe: Int, validCount: Int): String {
        if (validCount == 0) return "无有效样"
        return when {
            fresh > severe -> "偏轻"
            severe > fresh -> "偏重"
            else -> "居中"
        }
    }

    /** 中位数：排序后取中点，偶数个取两中点均值，抵抗极端分数干扰。 */
    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 零值统计：计数清零、分布空表、主导等级兜底为“未定”。 */
    private fun zeroStats(): RustStepStats {
        return RustStepStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            levelDistribution = emptyMap(),
            dominantLabel = StepLevel.UNKNOWN.label,
            avgDegree = 0.0,
            medianDegree = 0.0,
            avgLevelIndex = StepLevel.UNKNOWN.index.toDouble(),
            avgSeverity = 0.0,
            freshCount = 0,
            severeCount = 0,
            biasNote = "无有效样",
            maxIndex = StepLevel.UNKNOWN.index,
            invalidReasons = emptyMap()
        )
    }
}
