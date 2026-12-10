package io.legado.app.core.host.basketweaveweight

/** 排序批次汇总模型：总分均值、头部集中度与两段贡献合计。 */
data class WeightBatchSummary(
    /** 汇总所用方案。 */
    val scheme: WeightScheme,
    /** 条目总数。 */
    val totalCount: Int,
    /** 总分均值；无条目时记零。 */
    val meanTotal: Double,
    /** TopK 集中度：前 K 名总分之和占全批总分之比，0 到 1。 */
    val topKConcentration: Double,
    /** 成品段贡献合计。 */
    val qtyContributionTotal: Double,
    /** 细度段贡献合计。 */
    val fineContributionTotal: Double,
    /** 总分极差（最高减最低）；用于判断批次差距是否拉开。 */
    val scoreSpread: Double,
    /** 第一名总分占全批总分之比；头部一家独大的程度。 */
    val top1Concentration: Double,
    /** 成品段贡献占两段贡献合计之比；反映本批排序靠成品还是靠细度。 */
    val qtyStructureShare: Double
)

/**
 * 排序统计宿主：对一份排序报告做集中度与贡献结构分析。
 * 适用条件：方案已在 Host 层定好；本层只做聚合，不再改排名。
 */
object WeightStats {

    /** 主汇总入口：空报告返回零值汇总，不抛异常。 */
    fun summarize(report: WeightReport): WeightBatchSummary {
        val items = report.items
        if (items.isEmpty()) {
            return WeightBatchSummary(
                scheme = report.scheme,
                totalCount = 0,
                meanTotal = 0.0,
                topKConcentration = 0.0,
                qtyContributionTotal = 0.0,
                fineContributionTotal = 0.0,
                scoreSpread = 0.0,
                top1Concentration = 0.0,
                qtyStructureShare = 0.0
            )
        }

        val meanTotal = items.map { it.totalScore }.average()
        val qtyTotal = items.sumOf { it.qtyShare }
        val fineTotal = items.sumOf { it.fineShare }
        val spread = (items.maxOfOrNull { it.totalScore } ?: 0.0) -
            (items.minOfOrNull { it.totalScore } ?: 0.0)

        val allSum = items.sumOf { it.totalScore }
        val topSum = report.topK.sumOf { it.totalScore }
        val concentration = if (allSum > 0.0) topSum / allSum else 0.0

        val top1 = items.firstOrNull()?.totalScore ?: 0.0
        val top1Concentration = if (allSum > 0.0) top1 / allSum else 0.0
        val contributionSum = qtyTotal + fineTotal
        val qtyStructure = if (contributionSum > 0.0) qtyTotal / contributionSum else 0.0

        return WeightBatchSummary(
            scheme = report.scheme,
            totalCount = items.size,
            meanTotal = meanTotal,
            topKConcentration = concentration.coerceIn(0.0, 1.0),
            qtyContributionTotal = qtyTotal,
            fineContributionTotal = fineTotal,
            scoreSpread = spread,
            top1Concentration = top1Concentration.coerceIn(0.0, 1.0),
            qtyStructureShare = qtyStructure.coerceIn(0.0, 1.0)
        )
    }

    /** 前 N 名集中度：N 名总分占全批之比；N 非正时返回零。 */
    fun topNConcentration(report: WeightReport, n: Int): Double {
        if (n <= 0 || report.items.isEmpty()) return 0.0
        val allSum = report.items.sumOf { it.totalScore }
        if (allSum <= 0.0) return 0.0
        val headSum = report.items.take(n).sumOf { it.totalScore }
        return (headSum / allSum).coerceIn(0.0, 1.0)
    }

    /** 两套方案的总分均值差：细度优先均值减均衡均值；正值表示细度抬高了总分。 */
    fun meanScoreGap(items: List<WeightItem>, topK: Int): Double {
        val (balanced, fineness) = compareSchemes(items, topK)
        return fineness.meanTotal - balanced.meanTotal
    }

    /** 成品段贡献均值；空报告记零。 */
    fun meanQtyShare(report: WeightReport): Double =
        if (report.items.isEmpty()) 0.0 else report.items.map { it.qtyShare }.average()

    /** 细度段贡献均值；空报告记零。 */
    fun meanFineShare(report: WeightReport): Double =
        if (report.items.isEmpty()) 0.0 else report.items.map { it.fineShare }.average()

    /** TopK 编号清单；顺序与名次一致。 */
    fun topKIds(report: WeightReport): List<String> =
        report.topK.map { it.id }

    /** 首尾总分差：第一名减最后一名；空报告记零。 */
    fun scoreGapTopToBottom(report: WeightReport): Double {
        if (report.items.isEmpty()) return 0.0
        return (report.items.first().totalScore) - (report.items.last().totalScore)
    }

    /**
     * 排序倾向判定：成品段结构占比过半记「靠成品」，否则记「靠细度」。
     * 适用条件：给工艺单选配料策略时作参考，不改变排名。
     */
    fun schemePreference(report: WeightReport): String {
        val summary = summarize(report)
        return if (summary.qtyStructureShare >= 0.5) "靠成品量排序" else "靠细度排序"
    }

    /** 两套方案各自的头部编号清单，便于对照排名是否翻盘。 */
    fun leadersByScheme(items: List<WeightItem>, k: Int): Map<WeightScheme, List<String>> {
        val balanced = WeightHost.rank(items, WeightScheme.BALANCED, k)
        val fineness = WeightHost.rank(items, WeightScheme.FINENESS_FIRST, k)
        return mapOf(
            WeightScheme.BALANCED to topKIds(balanced),
            WeightScheme.FINENESS_FIRST to topKIds(fineness)
        )
    }

    /** 按细度段贡献从高到低排列的编号与贡献对；用于挑细篾主料。 */
    fun contributionRanking(report: WeightReport): List<Pair<String, Double>> =
        report.items.sortedByDescending { it.fineShare }.map { it.id to it.fineShare }

    /** 总分中位数：偶数条目取中间两项均值；空报告记零。 */
    fun medianScore(report: WeightReport): Double {
        val scores = report.items.map { it.totalScore }.sorted()
        if (scores.isEmpty()) return 0.0
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 全批总分清单，按名次顺序返回；供曲线与分布表取用。 */
    fun scoreList(report: WeightReport): List<Double> =
        report.items.map { it.totalScore }

    /** 两套方案各自榜首编号；条目为空时返回空串。 */
    fun schemeLeaderIds(items: List<WeightItem>, k: Int): Pair<String, String> {
        val balanced = WeightHost.rank(items, WeightScheme.BALANCED, k)
        val fineness = WeightHost.rank(items, WeightScheme.FINENESS_FIRST, k)
        return (balanced.items.firstOrNull()?.id ?: "") to
            (fineness.items.firstOrNull()?.id ?: "")
    }

    /** 两段贡献合计结构：成品段总量与细度段总量成对返回。 */
    fun contributionStructure(report: WeightReport): Pair<Double, Double> {
        val qty = report.items.sumOf { it.qtyShare }
        val fine = report.items.sumOf { it.fineShare }
        return qty to fine
    }

    /** 成品段原始得分均值；空报告记零。 */
    fun avgQtyScore(report: WeightReport): Double =
        if (report.items.isEmpty()) 0.0 else report.items.map { it.qtyScore }.average()

    /** 细度段原始得分均值；空报告记零。 */
    fun avgFineScore(report: WeightReport): Double =
        if (report.items.isEmpty()) 0.0 else report.items.map { it.fineScore }.average()

    /**
     * 是否头部集中：TopK 集中度超过阈值判为集中。
     * 阈值由调用方按工艺松紧给定，默认 0.5；空报告判不集中。
     */
    fun isConcentrated(report: WeightReport, threshold: Double = 0.5): Boolean {
        if (report.items.isEmpty()) return false
        val summary = summarize(report)
        return summary.topKConcentration >= threshold
    }

    /**
     * 双方案对照：同一批条目分别跑均衡与细度优先，返回两份汇总。
     * 适用条件：需要判断换方案会不会把头部排名翻盘时使用；TopK 两边同口径。
     */
    fun compareSchemes(items: List<WeightItem>, topK: Int): Pair<WeightBatchSummary, WeightBatchSummary> {
        val balanced = summarize(WeightHost.rank(items, WeightScheme.BALANCED, topK))
        val fineness = summarize(WeightHost.rank(items, WeightScheme.FINENESS_FIRST, topK))
        return balanced to fineness
    }

    /** 取头部条目清单；空批次返回空表。 */
    fun leaders(report: WeightReport, k: Int): List<WeightRanked> {
        if (k <= 0) return emptyList()
        return report.items.take(k)
    }
}
