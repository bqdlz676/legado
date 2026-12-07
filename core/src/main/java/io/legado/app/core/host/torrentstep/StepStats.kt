package io.legado.app.core.host.torrentstep

/**
 * 分级报告的二次统计：占比、主导级份额、跃迁密度、等级跨度、缺测比例、
 * 同级段分布与集中程度。
 *
 * 为什么单独一层：Host 负责“定级与计数”，Stats 负责“把计数换算成可比较的
 * 比例量与分布量”。比例口径统一在这里，避免展示层各自除以总数或有效数
 * 导致口径漂移。
 */
data class StepStats(
    val validCount: Int,
    val invalidCount: Int,
    val proportions: Map<WaterLevelGrade, Double>,
    val dominant: WaterLevelGrade,
    val dominantShare: Double,
    val transitionCount: Int,
    val transitionsPerSample: Double,
    val gradeSpan: Int,
    val invalidRatio: Double,
    val emptyGrades: List<WaterLevelGrade>,
    val runCount: Int,
    val longestRun: Int,
    val concentrationLabel: String
) {
    companion object {
        /** 空报告对应的零值统计，所有比例为 0，不返回 null */
        val EMPTY = StepStats(
            validCount = 0,
            invalidCount = 0,
            proportions = WaterLevelGrade.values().associateWith { 0.0 },
            dominant = WaterLevelGrade.NORMAL,
            dominantShare = 0.0,
            transitionCount = 0,
            transitionsPerSample = 0.0,
            gradeSpan = 0,
            invalidRatio = 0.0,
            emptyGrades = emptyList(),
            runCount = 0,
            longestRun = 0,
            concentrationLabel = "无样本"
        )
    }
}

/**
 * 分级统计计算器。
 *
 * 口径说明：
 * - 占比分母是有效样本数；缺测样本不参与占比，另算 invalidRatio（分母为总数）。
 * - transitionsPerSample = 跃迁次数 / 有效样本数，用于不同长度序列之间比较波动强弱。
 * - gradeSpan = 最高级序数 − 最低级序数，0 表示全程同级。
 * - longestRun 取最长同级连续段的样本数；runCount 为同级段总数。
 * - concentrationLabel 按主导级份额分档：≥0.6 集中，≥0.3 适中，其余分散。
 */
object StepStatsCalculator {

    fun from(report: StepReport): StepStats {
        if (report.validCount == 0) {
            return StepStats.EMPTY.copy(invalidCount = report.invalidCount)
        }

        val proportions = report.counts.mapValues { entry ->
            entry.value.toDouble() / report.validCount
        }
        val dominantShare = (report.counts[report.dominant] ?: 0).toDouble() / report.validCount
        val gradeSpan = report.maxGrade.ordinal - report.minGrade.ordinal
        val total = if (report.totalCount == 0) 1 else report.totalCount
        val emptyGrades = WaterLevelGrade.values().filter { (report.counts[it] ?: 0) == 0 }
        val longestRun = report.runs.maxOfOrNull { it.count } ?: 0
        val concentrationLabel = when {
            dominantShare >= 0.6 -> "集中"
            dominantShare >= 0.3 -> "适中"
            else -> "分散"
        }

        return StepStats(
            validCount = report.validCount,
            invalidCount = report.invalidCount,
            proportions = proportions,
            dominant = report.dominant,
            dominantShare = dominantShare,
            transitionCount = report.transitionCount,
            transitionsPerSample = report.transitionCount.toDouble() / report.validCount,
            gradeSpan = gradeSpan,
            invalidRatio = report.invalidCount.toDouble() / total,
            emptyGrades = emptyGrades,
            runCount = report.runs.size,
            longestRun = longestRun,
            concentrationLabel = concentrationLabel
        )
    }
}
