package io.legado.app.core.host.figurineweight

/**
 * 双权重排序批量统计：汇总均分、两段贡献占比与前列分数线。
 * 为什么单独成 Stats 层：排序在 Host，跨条读数属于评审视角，
 * 拆开后排序逻辑不混入统计分支，两套方案也可对照复核。
 * 适用条件：空名次表返回零值汇总，不抛异常。
 */
class FigurineWeightStats {

    /** 汇总结果：均分、两段平均占比与 TopK 分数线均为确定数值。 */
    data class WeightSummary(
        val valid: Int,
        val avgScore: Double,
        val avgYieldShare: Double,
        val avgHourShare: Double,
        val topThreshold: Double
    )

    /** 汇总入口：只统计名次表内合法记录。 */
    fun summarize(ranking: WeightRanking): WeightSummary {
        val records = ranking.records
        if (records.isEmpty()) {
            return WeightSummary(0, 0.0, 0.0, 0.0, 0.0)
        }
        var scoreSum = 0.0
        var yieldShareSum = 0.0
        var hourShareSum = 0.0
        for (record in records) {
            scoreSum += record.score
            yieldShareSum += record.yieldShare
            hourShareSum += record.hourShare
        }
        val size = records.size
        // 分数线取 TopK 末位总分；TopK 为空时回落全表末位，保证阈值有确定含义。
        val threshold = if (ranking.topK.isNotEmpty()) {
            ranking.topK.last().score
        } else {
            records.last().score
        }
        return WeightSummary(
            valid = size,
            avgScore = scoreSum / size,
            avgYieldShare = yieldShareSum / size,
            avgHourShare = hourShareSum / size,
            topThreshold = threshold
        )
    }

    /** 两套方案对照：分别跑一遍，返回方案到名次表的映射，供选型备注。 */
    fun compareSchemes(items: List<WeightItem>, topK: Int): Map<WeightScheme, WeightRanking> {
        val host = FigurineWeightHost()
        val result = HashMap<WeightScheme, WeightRanking>()
        // 逐方案独立排序：互不污染，权重口径各自闭合。
        for (scheme in WeightScheme.values()) {
            result[scheme] = host.rank(items, scheme, topK)
        }
        return result
    }

    /** 两段贡献合计：返回成品段与工时段的总贡献量，用于判断排序由哪段主导。 */
    fun contributionTotals(ranking: WeightRanking): Pair<Double, Double> {
        var yieldTotal = 0.0
        var hourTotal = 0.0
        for (record in ranking.records) {
            yieldTotal += record.yieldContrib
            hourTotal += record.hourContrib
        }
        return yieldTotal to hourTotal
    }

    /** 主导段判定：成品段合计不小于工时段合计记为成品主导，反之为工时主导。 */
    fun dominantSegment(ranking: WeightRanking): String {
        val (yieldTotal, hourTotal) = contributionTotals(ranking)
        return when {
            yieldTotal >= hourTotal -> "成品段主导"
            else -> "工时段主导"
        }
    }

    /** 前列名单：返回 TopK 条目的名称顺序；TopK 为空时回落全表前若干条。 */
    fun topNames(ranking: WeightRanking, limit: Int): List<String> {
        val source = if (ranking.topK.isNotEmpty()) ranking.topK else ranking.records
        val safeLimit = if (limit < 0) 0 else limit
        return source.take(safeLimit).map { it.name }
    }

    /** 分数档位：高分不低于 0.7，中分不低于 0.4，其余为低分；阈值固定便于跨批对照。 */
    fun scoreBands(ranking: WeightRanking): Map<String, Int> {
        val bands = HashMap<String, Int>()
        bands["高"] = 0
        bands["中"] = 0
        bands["低"] = 0
        for (record in ranking.records) {
            when {
                record.score >= 0.7 -> bands["高"] = (bands["高"] ?: 0) + 1
                record.score >= 0.4 -> bands["中"] = (bands["中"] ?: 0) + 1
                else -> bands["低"] = (bands["低"] ?: 0) + 1
            }
        }
        return bands
    }

    /** 两方案头名对照：返回方案到头名 id 的映射；空批头名回落空串。 */
    fun firstByScheme(items: List<WeightItem>): Map<WeightScheme, String> {
        val host = FigurineWeightHost()
        val firstMap = HashMap<WeightScheme, String>()
        for (scheme in WeightScheme.values()) {
            val ranking = host.rank(items, scheme, 1)
            firstMap[scheme] = ranking.records.firstOrNull()?.id ?: ""
        }
        return firstMap
    }

    /** 两段平均贡献：返回成品段与工时段的单条均值，空批回落 0。 */
    fun averageContribution(ranking: WeightRanking): Pair<Double, Double> {
        if (ranking.records.isEmpty()) {
            return 0.0 to 0.0
        }
        val (yieldTotal, hourTotal) = contributionTotals(ranking)
        val size = ranking.records.size
        return yieldTotal / size to hourTotal / size
    }

    /** 及格线条目：总分不低于全表均分的记录，供复盘头部与腰部分界。 */
    fun aboveAverage(ranking: WeightRanking): List<WeightRecord> {
        val summary = summarize(ranking)
        return ranking.records.filter { it.score >= summary.avgScore }
    }

    /** 全表名次名称顺序：按名次排列，供清单展示直接取用。 */
    fun rankedNames(ranking: WeightRanking): List<String> {
        return ranking.records.map { it.name }
    }

    /** 中位总分：偶数条取中间两条均值；空批回落 0，分母先判零。 */
    fun medianScore(ranking: WeightRanking): Double {
        val scores = ranking.records.map { it.score }
        if (scores.isEmpty()) {
            return 0.0
        }
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 最低总分：全表末位分数，空批回落 0。 */
    fun lowestScore(ranking: WeightRanking): Double {
        return ranking.records.lastOrNull()?.score ?: 0.0
    }

    /** 合法条目 id 清单：按名次排列，供外部回链核对原始条目。 */
    fun rankedIds(ranking: WeightRanking): List<String> {
        return ranking.records.map { it.id }
    }

    /** 合法条目条数：与 ranking.validCount 对齐，供统计口径交叉核对。 */
    fun validSize(ranking: WeightRanking): Int = ranking.records.size
}
