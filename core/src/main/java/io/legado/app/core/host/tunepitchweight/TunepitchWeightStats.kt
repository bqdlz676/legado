package io.legado.app.core.host.tunepitchweight

/**
 * 排序批次汇总：Composite 均值、两段贡献均值、榜首 id 与分数离散度。
 * 为什么单独汇总：双权重排序要回看整批是音准拉开差距还是工时拉开差距，
 * 单看榜首分数看不出维度结构。
 */
data class TunepitchWeightSummary(
    val total: Int,
    val avgComposite: Double,
    val avgPitchContribution: Double,
    val avgHourContribution: Double,
    val scoreSpread: Double,
    val bestId: String,
    val pitchDriven: Boolean
)

/**
 * 排序汇总宿主：只对已排序结果做聚合，不重复归一化。
 * 空批返回全零与空榜首，保证空态可画空表。
 */
class TunepitchWeightStats {

    /** 汇总入口：累加 Composite 与两段贡献，比较均值判断本批由哪一维度主导。 */
    fun summarize(ranked: List<TunepitchWeightRanked>): TunepitchWeightSummary {
        val total = ranked.size
        if (total == 0) {
            return TunepitchWeightSummary(
                total = 0,
                avgComposite = 0.0,
                avgPitchContribution = 0.0,
                avgHourContribution = 0.0,
                scoreSpread = 0.0,
                bestId = "",
                pitchDriven = false
            )
        }

        var compositeSum = 0.0
        var pitchSum = 0.0
        var hourSum = 0.0
        var maxComposite = Double.NEGATIVE_INFINITY
        var minComposite = Double.POSITIVE_INFINITY
        for (row in ranked) {
            compositeSum += row.composite
            pitchSum += row.pitchContribution
            hourSum += row.hourContribution
            if (row.composite > maxComposite) maxComposite = row.composite
            if (row.composite < minComposite) minComposite = row.composite
        }

        val avgComposite = compositeSum / total
        val avgPitch = pitchSum / total
        val avgHour = hourSum / total
        // 主导维度：音准段均值高于工时段即记为音准驱动，供方案调权参考。
        val pitchDriven = avgPitch >= avgHour
        val bestId = ranked.firstOrNull()?.id ?: ""
        val scoreSpread = if (total == 1) 0.0 else maxComposite - minComposite

        return TunepitchWeightSummary(
            total = total,
            avgComposite = avgComposite,
            avgPitchContribution = avgPitch,
            avgHourContribution = avgHour,
            scoreSpread = scoreSpread,
            bestId = bestId,
            pitchDriven = pitchDriven
        )
    }

    /** 音准段占比均值：解释榜首群体靠前主要来自哪一段。 */
    fun averagePitchShare(ranked: List<TunepitchWeightRanked>): Double {
        if (ranked.isEmpty()) return 0.0
        return ranked.map { it.pitchShare }.average()
    }

    /** 工时段占比均值：与音准占比互补，两段合计应回到 1。 */
    fun averageHourShare(ranked: List<TunepitchWeightRanked>): Double {
        if (ranked.isEmpty()) return 0.0
        return ranked.map { it.hourShare }.average()
    }

    /** 音准归一化均值：衡量本批音准整体水平，0–1 口径。 */
    fun averagePitchNorm(ranked: List<TunepitchWeightRanked>): Double {
        if (ranked.isEmpty()) return 0.0
        return ranked.map { it.pitchNorm }.average()
    }

    /** 工时得分均值：衡量本批省工整体水平，0–1 口径，越高越省工。 */
    fun averageHourScore(ranked: List<TunepitchWeightRanked>): Double {
        if (ranked.isEmpty()) return 0.0
        return ranked.map { it.hourScore }.average()
    }

    /** 维度差：音准段均值减工时段均值，正值说明本批由音准拉开差距。 */
    fun dimensionGap(ranked: List<TunepitchWeightRanked>): Double {
        val summary = summarize(ranked)
        return summary.avgPitchContribution - summary.avgHourContribution
    }

    /** 方案标签清单：供台账表头固定铺排，避免方案名随批次漂移。 */
    fun schemeLabels(): List<String> = TunepitchWeightScheme.entries.map { it.label }

    /** 榜首优势口径：与 Host 同一 Composite 口径，供名次稳定性回看。 */
    fun leaderMargin(ranked: List<TunepitchWeightRanked>): Double {
        if (ranked.size < 2) return 0.0
        return ranked[0].composite - ranked[1].composite
    }

    /** 高分区件数：Composite 不低于 0.6 的条目数，供分档排样。 */
    fun topTierCount(ranked: List<TunepitchWeightRanked>, threshold: Double = 0.6): Int {
        return ranked.count { it.composite >= threshold }
    }

    /** 名次清单口径：只返回 id 与名次，供两方案名次对照铺表。 */
    fun rankBoard(ranked: List<TunepitchWeightRanked>): List<Pair<String, Int>> {
        return ranked.map { it.id to it.rank }
    }

    /** 方案偏好注记：本批由哪一维度主导，返回一句工艺口径文字。 */
    fun dominanceNote(ranked: List<TunepitchWeightRanked>): String {
        val summary = summarize(ranked)
        return if (summary.pitchDriven) "本批名次主要由音准精度拉开" else "本批名次主要由制作工时拉开"
    }

    /** 条目总数口径：与汇总 total 同源，供台账核对清单长度。 */
    fun itemCount(ranked: List<TunepitchWeightRanked>): Int = ranked.size

    /** 低分区件数：Composite 低于阈值的条目，供返工清单圈选。 */
    fun lowTierCount(ranked: List<TunepitchWeightRanked>, threshold: Double = 0.3): Int {
        return ranked.count { it.composite < threshold }
    }

    /** 最高分条目口径：榜首 id 与 Composite 一并回传，供榜单抬头展示。 */
    fun bestEntry(ranked: List<TunepitchWeightRanked>): Pair<String, Double> {
        val first = ranked.firstOrNull() ?: return "" to 0.0
        return first.id to first.composite
    }
}
