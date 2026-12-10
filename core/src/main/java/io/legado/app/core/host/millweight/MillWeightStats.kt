package io.legado.app.core.host.millweight

/**
 * 地块榜单汇总：总分、两路贡献合计、榜首地块与均值。
 * 空清单返回零值确定对象；失实记录单列，不进贡献合计。
 */
class MillWeightStats {

    /** 汇总全量评分清单；rejected 为失实条数，由调用方从榜单带入。 */
    fun summarize(scores: List<MillWeightScore>, rejected: Int): MillWeightSummary {
        val valid = scores.filter { it.isOk() }
        val totalScore = valid.sumOf { it.totalScore }
        val totalArea = valid.sumOf { it.areaContrib }
        val totalYield = valid.sumOf { it.yieldContrib }
        val top = valid.maxByOrNull { it.totalScore }?.plotId
        return MillWeightSummary(
            valid = valid.size,
            rejected = rejected,
            totalScore = totalScore,
            totalAreaContrib = totalArea,
            totalYieldContrib = totalYield,
            topPlotId = top
        )
    }

    /** 平均评分；无参评地块返回 0。 */
    fun avgScore(scores: List<MillWeightScore>): Double {
        val valid = scores.filter { it.isOk() }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.totalScore }.average()
    }

    /** 面积路贡献占总贡献的百分比；总贡献为 0 时返回 0，不做除零。 */
    fun areaContribShare(scores: List<MillWeightScore>): Double {
        val valid = scores.filter { it.isOk() }
        val area = valid.sumOf { it.areaContrib }
        val yield = valid.sumOf { it.yieldContrib }
        val total = area + yield
        if (total <= 0.0) return 0.0
        return area / total * 100.0
    }

    /** 取榜单前 n 名；n 非正返回空清单，超过长度返回全量。 */
    fun topN(scores: List<MillWeightScore>, n: Int): List<MillWeightScore> {
        if (n <= 0) return emptyList()
        return scores.filter { it.isOk() }.sortedByDescending { it.totalScore }.take(n)
    }

    /** 榜首地块评分；空清单返回 null。 */
    fun champion(scores: List<MillWeightScore>): MillWeightScore? {
        return scores.filter { it.isOk() }.maxByOrNull { it.totalScore }
    }

    /** 失实原因计数：键为错误码，值为条数；空清单返回空表。 */
    fun rejectionBreakdown(scores: List<MillWeightScore>): Map<Int, Int> {
        return scores.filter { !it.isOk() }
            .groupBy { it.errorCode }
            .mapValues { it.value.size }
    }

    /** 参评入榜率：清单为空返回 0。 */
    fun admitRate(scores: List<MillWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.count { it.isOk() }.toDouble() / scores.size
    }

    /** 参评地块数；失实条目不计入。 */
    fun validCount(scores: List<MillWeightScore>): Int {
        return scores.count { it.isOk() }
    }

    /** 面积路平均贡献；无参评返回 0。 */
    fun avgAreaContrib(scores: List<MillWeightScore>): Double {
        val valid = scores.filter { it.isOk() }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.areaContrib }.average()
    }

    /** 单产路平均贡献；无参评返回 0。 */
    fun avgYieldContrib(scores: List<MillWeightScore>): Double {
        val valid = scores.filter { it.isOk() }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.yieldContrib }.average()
    }

    /** 三档评分计数：键为档名，值为条数；空清单三档皆零。 */
    fun bandCounts(scores: List<MillWeightScore>): Map<String, Int> {
        val host = MillWeightHost()
        val counts = mutableMapOf(
            MillWeightBand.LABEL_HIGH to 0,
            MillWeightBand.LABEL_MID to 0,
            MillWeightBand.LABEL_LOW to 0
        )
        scores.filter { it.isOk() }.forEach { score ->
            val band = host.bandOf(score.totalScore)
            counts[band] = (counts[band] ?: 0) + 1
        }
        return counts.toMap()
    }

    /** 榜首地块一句话注记；空清单返回 null。 */
    fun topPlotSummary(scores: List<MillWeightScore>): String? {
        val champion = champion(scores) ?: return null
        return "${champion.plotId} 总分 ${"%.3f".format(champion.totalScore)}"
    }
}
