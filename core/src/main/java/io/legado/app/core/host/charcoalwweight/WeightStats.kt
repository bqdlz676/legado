package io.legado.app.core.host.charcoalwweight

/**
 * 排序结果统计：两套方案对比、均分、头名与贡献结构复核。
 * 空结果返回零值确定对象，不抛异常。
 */
data class SchemeComparison(
    val schemeA: String,
    val schemeB: String,
    val avgScoreA: Double,
    val avgScoreB: Double,
    val topA: String,
    val topB: String,
    val sameTop: Boolean,
    val scoreDelta: Double,
)

class WeightStats {

    /** 两套方案对比：比较均分、头名是否一致与分差方向。 */
    fun compareSchemes(resultA: WeightResult, resultB: WeightResult): SchemeComparison {
        val avgA = averageScore(resultA)
        val avgB = averageScore(resultB)
        val topA = topId(resultA)
        val topB = topId(resultB)
        return SchemeComparison(
            schemeA = resultA.scheme.label,
            schemeB = resultB.scheme.label,
            avgScoreA = avgA,
            avgScoreB = avgB,
            topA = topA,
            topB = topB,
            sameTop = topA == topB && topA.isNotBlank(),
            scoreDelta = avgA - avgB,
        )
    }

    /** 综合分均值：无条目返回 0。 */
    fun averageScore(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.map { it.score }.average()
    }

    /** 出炭率均值：反映一批窑次的整体炭效。 */
    fun averageRate(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.map { it.rate }.average()
    }

    /** 头名编号：无条目返回空串，由上层判空。 */
    fun topId(result: WeightResult): String {
        return result.topK.firstOrNull()?.id ?: ""
    }

    /** 出炭段平均占比：接近方案出炭权重说明得分主要由炭效拉动。 */
    fun averageCharcoalShare(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.map { it.charcoalShare }.average()
    }

    /** 贡献结构自检：每条两段占比之和应接近 1，返回偏差最大值供复核。 */
    fun shareDrift(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.maxOf { kotlin.math.abs(it.charcoalShare + it.woodShare - 1.0) }
    }

    /** 高分窑次条数：综合分达到给定阈值的条目数。 */
    fun countAbove(result: WeightResult, threshold: Double): Int {
        return result.entries.count { it.score >= threshold }
    }

    /** 出炭率最高的窑次编号；无条目返回空串。 */
    fun bestRateId(result: WeightResult): String {
        return result.entries.maxByOrNull { it.rate }?.id ?: ""
    }

    /** 平均柴炭比：数值越低整体越省柴；出炭为零的哨兵值不参与均值。 */
    fun averageRatio(result: WeightResult): Double {
        val finite = result.entries.filter { it.ratio < 1e9 }
        if (finite.isEmpty()) return 0.0
        return finite.map { it.ratio }.average()
    }

    /** 方案对比胜者：按均分判定，平分记均衡（返回 A）。 */
    fun schemeWinner(comparison: SchemeComparison): String {
        return when {
            comparison.avgScoreA > comparison.avgScoreB -> comparison.schemeA
            comparison.avgScoreB > comparison.avgScoreA -> comparison.schemeB
            else -> comparison.schemeA
        }
    }

    /** 头名两段贡献是否都非零：全靠一段拉动的头名在注记里需复核。 */
    fun topBalanced(result: WeightResult): Boolean {
        val top = result.topK.firstOrNull() ?: return false
        return top.charcoalShare > 0.0 && top.woodShare > 0.0
    }

    /** 综合分极差：最高与最低分之差，反映窑次之间的分化程度。 */
    fun scoreSpread(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        val scores = result.entries.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /** 前列覆盖率：TopK 条数占有效窑次的比例。 */
    fun topKCoverage(result: WeightResult): Double {
        if (result.total <= 0) return 0.0
        return result.topK.size.toDouble() / result.total
    }

    /** 出炭段得分总和：复核加权合成时出炭维度的拉动总量。 */
    fun totalCharcoalWeighted(result: WeightResult): Double {
        return result.entries.sumOf { it.rateScore * result.scheme.wCharcoal }
    }

    /** 名次是否连续从 1 递增：排序复检入口，断号说明排名环节有缺漏。 */
    fun ranksContinuous(result: WeightResult): Boolean {
        if (result.entries.isEmpty()) return false
        return result.entries.map { it.rank } == (1..result.entries.size).toList()
    }

    /** 方案权重是否互补：两段权重之和应等于 1，用于校验方案配置。 */
    fun schemeBalanced(scheme: WeightScheme): Boolean {
        return kotlin.math.abs(scheme.wCharcoal + scheme.wWood - 1.0) <= 1e-9
    }
}
