package io.legado.app.core.host.gritweight

/**
 * 排序结果统计：总分均值、两段占比与贡献均值、最优/最差条目。
 *
 * 聚合只吃 Host 产出的 RankResult；失败结果（条目为空）不计入均值与极值。
 * 空集合返回确定性初值，不抛异常。
 */
data class WeightStats(
    val total: Int,
    val avgScore: Double,
    val avgRatePart: Double,
    val avgStonePart: Double,
    val avgRateContribution: Double,
    val avgStoneContribution: Double,
    val bestId: String?,
    val worstId: String?,
    val bestScore: Double,
    val worstScore: Double
)

/** 流式聚合器：跨多条 RankResult 累计得分、两段占比与加权贡献。 */
class WeightStatsAggregator {

    private var count = 0
    private var scoreSum = 0.0
    private var rateSum = 0.0
    private var stoneSum = 0.0
    private var rateContribSum = 0.0
    private var stoneContribSum = 0.0
    private var best: ScoreEntry? = null
    private var worst: ScoreEntry? = null

    /** 并入一条排序结果；空条目结果直接忽略。 */
    fun add(result: RankResult) {
        result.entries.forEach { entry ->
            count += 1
            scoreSum += entry.score
            rateSum += entry.ratePart
            stoneSum += entry.stonePart
            rateContribSum += entry.rateContribution
            stoneContribSum += entry.stoneContribution
            best = pickBetter(best, entry)
            worst = pickWorse(worst, entry)
        }
    }

    /** 批量并入，等价于逐条 add。 */
    fun addAll(results: List<RankResult>) {
        results.forEach { add(it) }
    }

    /** 汇总；无样本时最优/最差为 null，均值归零。 */
    fun summarize(): WeightStats {
        if (count == 0) {
            return WeightStats(
                total = 0,
                avgScore = 0.0,
                avgRatePart = 0.0,
                avgStonePart = 0.0,
                avgRateContribution = 0.0,
                avgStoneContribution = 0.0,
                bestId = null,
                worstId = null,
                bestScore = 0.0,
                worstScore = 0.0
            )
        }
        return WeightStats(
            total = count,
            avgScore = scoreSum / count,
            avgRatePart = rateSum / count,
            avgStonePart = stoneSum / count,
            avgRateContribution = rateContribSum / count,
            avgStoneContribution = stoneContribSum / count,
            bestId = best?.id,
            worstId = worst?.id,
            bestScore = best?.score ?: 0.0,
            worstScore = worst?.score ?: 0.0
        )
    }

    /** 取得分较高者；并列保留先入者，保证聚合顺序可复现。 */
    private fun pickBetter(current: ScoreEntry?, candidate: ScoreEntry): ScoreEntry {
        if (current == null || candidate.score > current.score) return candidate
        return current
    }

    /** 取得分较低者；并列保留先入者，理由同 pickBetter。 */
    private fun pickWorse(current: ScoreEntry?, candidate: ScoreEntry): ScoreEntry {
        if (current == null || candidate.score < current.score) return candidate
        return current
    }

    /** 当前样本数，供上层判断均值口径是否可用。 */
    fun sampleCount(): Int = count
}
