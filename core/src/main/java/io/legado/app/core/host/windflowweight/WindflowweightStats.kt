package io.legado.app.core.host.windflowweight

/**
 * 排序结果统计：头名、均值得分、两段份额均值；空结果回落零值，对象始终确定。
 */
data class WindflowweightStats(
    val validCount: Int,
    val invalidCount: Int,
    val topId: String,
    val topScore: Double,
    val averageScore: Double,
    val averageAreaShare: Double,
    val averageLaborShare: Double,
    val schemeLabel: String
)

/**
 * 排序统计归集器：只对已排序条目求均值；分母先判零，避免空批除零。
 */
class WindflowweightStatsCollector {

    fun tally(model: WindflowweightModel): WindflowweightStats {
        val entries = model.entries
        val n = entries.size
        var sumScore = 0.0
        var sumAreaShare = 0.0
        var sumLaborShare = 0.0

        for (entry in entries) {
            sumScore += entry.score
            sumAreaShare += entry.areaShare
            sumLaborShare += entry.laborShare
        }

        val averageScore = if (n > 0) sumScore / n else 0.0
        val averageAreaShare = if (n > 0) sumAreaShare / n else 0.0
        val averageLaborShare = if (n > 0) sumLaborShare / n else 0.0

        return WindflowweightStats(
            validCount = n,
            invalidCount = model.invalidCount,
            topId = model.topId(),
            topScore = model.topScore(),
            averageScore = averageScore,
            averageAreaShare = averageAreaShare,
            averageLaborShare = averageLaborShare,
            schemeLabel = model.scheme.label
        )
    }

    // 份额合计：批量内面积份额与工时份额各自合计；正常批量应趋近 1，可用于校验。
    fun shareSums(model: WindflowweightModel): Pair<Double, Double> {
        var area = 0.0
        var labor = 0.0
        for (entry in model.entries) {
            area += entry.areaShare
            labor += entry.laborShare
        }
        return area to labor
    }

    // 得分区间：返回最低分与最高分；空结果双落零。
    fun scoreRange(model: WindflowweightModel): Pair<Double, Double> {
        if (model.entries.isEmpty()) return 0.0 to 0.0
        var min = model.entries[0].score
        var max = model.entries[0].score
        for (entry in model.entries) {
            if (entry.score < min) min = entry.score
            if (entry.score > max) max = entry.score
        }
        return min to max
    }

    // 得分离散度：最高分减最低分；空结果回落零，供判断排序梯队是否拉开。
    fun dispersion(model: WindflowweightModel): Double {
        val range = scoreRange(model)
        return range.second - range.first
    }

    // 两段份额均值差：面积份额均值减工时份额均值的绝对值，反映批量偏科程度。
    fun shareGap(model: WindflowweightModel): Double {
        val stats = tally(model)
        return Math.abs(stats.averageAreaShare - stats.averageLaborShare)
    }

    // 非法率：被剔除条目占原始批量的比例；空批回落零。
    fun invalidRate(model: WindflowweightModel, originalCount: Int): Double {
        if (originalCount == 0) return 0.0
        return model.invalidCount.toDouble() / originalCount
    }

    // 前三名名次条目标签：不足三名按实际条数回写；空批回落空表，不补占位条目。
    fun topLabels(model: WindflowweightModel): List<String> {
        return model.topList(3).map { it.label() }
    }

    // 方案权重文字：回写“面积权重/工时权重”，供结果单留痕用的是哪套口径。
    fun weightLabel(model: WindflowweightModel): String {
        val a = String.format("%.2f", model.scheme.areaWeight)
        val b = String.format("%.2f", model.scheme.laborWeight)
        return "${model.scheme.label} $a/$b"
    }
}
