package io.legado.app.core.host.shedweight

/**
 * 双权重排序批量汇总。
 * 为什么 Stats 只吃 RankResult：分解口径已在 Host 固化，汇总层不再重算贡献；
 * 适用条件：结果可为空，空结果返零值快照，不抛异常、不返回 null。
 */
class ShedweightStats {

    /**
     * 单方案汇总快照。
     */
    data class SchemeSummary(
        val schemeLabel: String,
        val entryCount: Int,
        val avgScore: Double,
        val avgDensityShare: Double,
        val avgCostShare: Double,
        val topName: String,
        val topScore: Double,
        val zeroScoreCount: Int
    )

    /**
     * 汇总一次排序结果。
     * 分母取排名条目数；空结果各均值返 0，先判分母再除，杜绝除零。
     */
    fun summarize(result: RankResult): SchemeSummary {
        val entries = result.entries
        if (entries.isEmpty()) {
            return SchemeSummary(
                schemeLabel = result.scheme.label,
                entryCount = 0,
                avgScore = 0.0,
                avgDensityShare = 0.0,
                avgCostShare = 0.0,
                topName = "",
                topScore = 0.0,
                zeroScoreCount = 0
            )
        }
        val n = entries.size.toDouble()
        val avgScore = entries.sumOf { it.totalScore } / n
        val avgDensityShare = entries.sumOf { it.densityShare } / n
        val avgCostShare = entries.sumOf { it.costShare } / n
        val top = entries.first()
        val zeroScoreCount = entries.count { it.totalScore <= 0.0 }
        return SchemeSummary(
            schemeLabel = result.scheme.label,
            entryCount = entries.size,
            avgScore = avgScore,
            avgDensityShare = avgDensityShare,
            avgCostShare = avgCostShare,
            topName = top.name,
            topScore = top.totalScore,
            zeroScoreCount = zeroScoreCount
        )
    }

    /**
     * 两套方案对照：同一批条目分别按均衡与省草优先排序，返回两套榜首与均分差。
     * 为什么在 Stats 里跑两遍：方案对照是汇总视角，Host 单遍排序不背对照职责。
     */
    fun compareSchemes(items: List<WeightItem>, host: ShedweightHost): SchemeContrast {
        val balanced = host.rank(items, WeightScheme.BALANCED, items.size.coerceAtLeast(1))
        val saving = host.rank(items, WeightScheme.GRASS_SAVING, items.size.coerceAtLeast(1))
        val balSummary = summarize(balanced)
        val saveSummary = summarize(saving)
        // 均分差：省草方案均分减均衡方案均分，为正说明省草口径下整体评价更高
        val avgScoreGap = saveSummary.avgScore - balSummary.avgScore
        return SchemeContrast(
            balancedTop = balSummary.topName,
            savingTop = saveSummary.topName,
            balancedAvgScore = balSummary.avgScore,
            savingAvgScore = saveSummary.avgScore,
            avgScoreGap = avgScoreGap
        )
    }

    /**
     * 方案对照快照。
     */
    data class SchemeContrast(
        val balancedTop: String,
        val savingTop: String,
        val balancedAvgScore: Double,
        val savingAvgScore: Double,
        val avgScoreGap: Double
    )

    // 分解自洽校验：逐条看两段占比之和是否落在 1 附近；总分为 0 的条目占比记 0，不参与校验。
    // 适用条件：供测试与验收快速发现贡献分解口径漂移。
    fun shareSumConsistent(result: RankResult, tolerance: Double): Boolean {
        for (entry in result.entries) {
            if (entry.totalScore <= 0.0) continue
            val sum = entry.densityShare + entry.costShare
            if (Math.abs(sum - 1.0) > tolerance) return false
        }
        return true
    }

    // 高密实条目数：密实归一化达到 0.8 以上的条目，供选型时看密实梯队厚度
    fun denseEntryCount(result: RankResult): Int {
        return result.entries.count { it.densityNorm >= 0.8 }
    }

    // 省草条目数：耗草归一化低于 0.3 的条目，草料紧张时优先从这批里挑
    fun lowCostEntryCount(result: RankResult): Int {
        return result.entries.count { it.costNorm <= 0.3 }
    }

    // 总分合计：排名条目综合分之和，作集中度与均分的公共分母；空表返 0
    fun totalScore(result: RankResult): Double {
        return result.entries.sumOf { it.totalScore }
    }

    // 榜首集中度：榜首分数占总分的比例；总分非正时返 0，先判分母再除
    fun topConcentration(result: RankResult): Double {
        val total = totalScore(result)
        if (total <= 0.0 || result.entries.isEmpty()) return 0.0
        return (result.entries.first().totalScore / total).coerceIn(0.0, 1.0)
    }

    // 平均密实归一化：看一批蓑衣整体密实梯队厚度；空表返 0
    fun averageDensityNorm(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.densityNorm } / result.entries.size.toDouble()
    }

    // 平均耗草归一化：看一批蓑衣整体费草程度；空表返 0
    fun averageCostNorm(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.costNorm } / result.entries.size.toDouble()
    }

    // 密实榜首名：只按密实度挑，不看耗草；并列时取名称靠前的一条
    fun bestDensityName(items: List<WeightItem>, host: ShedweightHost): String {
        if (items.isEmpty()) return ""
        return items.maxWith(compareByDescending<WeightItem> { it.densityScore }.thenBy { it.name }).name
    }

    // 最省草条目名：只按耗草量挑，耗草相同取名称靠前的一条
    fun lowestCostName(items: List<WeightItem>, host: ShedweightHost): String {
        if (items.isEmpty()) return ""
        return items.minWith(compareBy<WeightItem> { it.grassCost }.thenBy { it.name }).name
    }

    // 零分条目数：综合分非正的条目，选型时应先复核是否脏值清洗残留
    fun zeroScoreEntries(result: RankResult): List<RankedEntry> {
        return result.entries.filter { it.totalScore <= 0.0 }
    }

    // 排名条目名称序列：与结果名次一一对应，供上层做名次对账
    fun entryNames(result: RankResult): List<String> = result.entries.map { it.name }

    // 密实段贡献均值：看一批排序里密实口径的平均发力程度；空表返 0
    fun averageDensityContrib(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.densityContrib } / result.entries.size.toDouble()
    }

    // 省草段贡献均值：看一批排序里省草口径的平均发力程度；空表返 0
    fun averageCostContrib(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.costContrib } / result.entries.size.toDouble()
    }

    // 综合分极差：榜首分数减榜尾分数，看一批条目评价拉开的跨度；空表返 0
    fun scoreSpread(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.maxOf { it.totalScore } - result.entries.minOf { it.totalScore }
    }

    // 榜首条目名：空结果返空串，不返 null
    fun topEntryName(result: RankResult): String = result.entries.firstOrNull()?.name ?: ""

    // 得分非负复核：清洗后综合分不应出现负值，发现负值即口径漂移信号
    fun allScoresNonNegative(result: RankResult): Boolean {
        return result.entries.all { it.totalScore >= 0.0 }
    }

    // 截断标志直读：批量入口判断原条目是否被 TopK 裁掉
    fun wasTruncated(result: RankResult): Boolean = result.truncated

    // 排名首位与末位分差条目：供选型时判断梯队两头差距；空表返空表
    fun scoreEndpoints(result: RankResult): Pair<Double, Double> {
        if (result.entries.isEmpty()) return 0.0 to 0.0
        return result.entries.first().totalScore to result.entries.last().totalScore
    }
}
