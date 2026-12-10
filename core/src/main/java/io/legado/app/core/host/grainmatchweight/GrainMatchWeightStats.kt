package io.legado.app.core.host.grainmatchweight

/**
 * 双权重排序批量汇总（Stats 层）。
 *
 * 职责：对一份评分榜单做计数、均分、中位分、头名、贡献合计与结构占比。
 * 边界：空榜单返回全零确定对象，不抛异常、不除零。
 */

/** 榜单汇总结果。 */
data class GrainMatchSummary(
    val count: Int,
    val avgScore: Double,
    val medianScore: Double,
    val top1Id: String,
    val top1MatchContrib: Double,
    val sumMatchContrib: Double,
    val sumWorkContrib: Double,
    val avgMatchShare: Double
)

object GrainMatchWeightStats {

    /**
     * 汇总一份已评分榜单。
     * 为什么按榜单而非原始件汇总：榜单可能已截断 TopK，
     * 汇总口径必须与上层看到的榜单一致，避免合计对不上展示值。
     * 幂等：只读列表，不修改元素。
     */
    fun summarize(scores: List<GrainMatchScore>): GrainMatchSummary {
        if (scores.isEmpty()) {
            return GrainMatchSummary(
                count = 0,
                avgScore = 0.0,
                medianScore = 0.0,
                top1Id = "",
                top1MatchContrib = 0.0,
                sumMatchContrib = 0.0,
                sumWorkContrib = 0.0,
                avgMatchShare = 0.0
            )
        }

        val avg = scores.sumOf { it.totalScore } / scores.size
        val median = medianOf(scores.map { it.totalScore })
        val top1 = scores.minByOrNull { it.rank } ?: scores.first()
        val matchSum = scores.sumOf { it.matchContrib }
        val workSum = scores.sumOf { it.workContrib }
        val shareAvg = scores.sumOf { it.matchShare } / scores.size

        return GrainMatchSummary(
            count = scores.size,
            avgScore = avg,
            medianScore = median,
            top1Id = top1.itemId,
            top1MatchContrib = top1.matchContrib,
            sumMatchContrib = matchSum,
            sumWorkContrib = workSum,
            avgMatchShare = shareAvg
        )
    }

    /**
     * 中位分：偶数件取中间两件均值。
     * 为什么看中位分：均分易被极端件拉高，中位分更能代表榜单中段水平。
     */
    private fun medianOf(values: List<Double>): Double {
        val sorted = values.sorted()
        val n = sorted.size
        if (n == 0) {
            return 0.0
        }
        return if (n % 2 == 1) {
            sorted[n / 2]
        } else {
            (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
        }
    }

    /**
     * 贡献结构占比：纹路贡献占两项贡献合计的比例。
     * 适用条件：空榜单或合计为零时返回 0，不做除零。
     */
    fun matchShare(summary: GrainMatchSummary): Double {
        val total = summary.sumMatchContrib + summary.sumWorkContrib
        if (total <= 0.0) {
            return 0.0
        }
        return summary.sumMatchContrib / total
    }

    /**
     * 榜单头尾分差：头名总分与末名总分之差。
     * 适用条件：衡量榜单区分度；空榜单返回 0。
     */
    fun scoreSpread(scores: List<GrainMatchScore>): Double {
        if (scores.isEmpty()) {
            return 0.0
        }
        return scores.maxOf { it.totalScore } - scores.minOf { it.totalScore }
    }
}

/** 两套方案对比清单的汇总结果。 */
data class GrainMatchContrastSummary(
    val count: Int,
    /** 平均摆动绝对值。 */
    val avgSwingAbs: Double,
    /** 摆动达到高敏感阈值的件数。 */
    val highSwingCount: Int,
    /** 在匹配优先方案下更占优的件数。 */
    val matchFavoredCount: Int
)

object GrainMatchContrastStats {

    /**
     * 汇总方案对比清单。
     * 为什么单列高摆动件：这些件的名次随权重口径变化，
     * 配双定稿前需要人工复核，不能直接按单一方案落榜。
     * 幂等：只读清单，不修改元素。
     */
    fun summarize(contrasts: List<GrainMatchContrast>): GrainMatchContrastSummary {
        if (contrasts.isEmpty()) {
            return GrainMatchContrastSummary(
                count = 0,
                avgSwingAbs = 0.0,
                highSwingCount = 0,
                matchFavoredCount = 0
            )
        }

        val swingAbsSum = contrasts.sumOf { GrainMatchWeightModel.swingAbs(it) }
        val high = contrasts.count {
            GrainMatchWeightModel.swingAbs(it) >= GrainMatchWeightModel.HIGH_SWING
        }
        val favored = contrasts.count { it.favored == GrainMatchScheme.MATCH_FIRST }

        return GrainMatchContrastSummary(
            count = contrasts.size,
            avgSwingAbs = swingAbsSum / contrasts.size,
            highSwingCount = high,
            matchFavoredCount = favored
        )
    }
}
