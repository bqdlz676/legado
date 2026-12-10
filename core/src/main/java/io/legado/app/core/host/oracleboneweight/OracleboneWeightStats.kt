package io.legado.app.core.host.oracleboneweight

/**
 * 双权重排序（weight）统计层：汇总 TopK 的分项贡献占比与均值。
 * 为什么占比按 TopK 内部算：排序关注点在前列条目，全量均值会被长尾摊薄，
 * 两项贡献份额应在同一候选集合内对照。适用条件：入参为任意 WeightOutcome。
 */
class OracleboneWeightStats {

    /** 汇总结果：条目数、方案、变数均值、笔画均值、榜首分、两项贡献份额。 */
    data class WeightStats(
        /** 参与排序的条目总数。 */
        val entryCount: Int,

        /** 排序方案。 */
        val scheme: WeightScheme,

        /** TopK 内变数计数均值。 */
        val avgChange: Double,

        /** TopK 内笔画计数均值。 */
        val avgStroke: Double,

        /** TopK 榜首总分；TopK 为空时为空值占位由 topScore 表达。 */
        val topScore: Double?,

        /** TopK 内变数贡献占总分份额，无总分时为零。 */
        val changeShare: Double,

        /** TopK 内笔画贡献占总分份额，无总分时为零。 */
        val strokeShare: Double
    )

    /** 由 Host 出参汇总；TopK 为空时均值与份额归零，榜首置空。 */
    fun summarize(outcome: WeightOutcome): WeightStats {
        val top = outcome.topK
        val count = top.size
        val avgChange = avgOf(top.map { it.entry.changeCount })
        val avgStroke = avgOf(top.map { it.entry.strokeCount })
        val topScore = top.firstOrNull()?.score
        val changeTotal = top.sumOf { it.changePart }
        val strokeTotal = top.sumOf { it.strokePart }
        val grand = changeTotal + strokeTotal

        return WeightStats(
            entryCount = outcome.totalEntries,
            scheme = outcome.scheme,
            avgChange = avgChange,
            avgStroke = avgStroke,
            topScore = topScore,
            changeShare = share(changeTotal, grand),
            strokeShare = share(strokeTotal, grand)
        )
    }

    /**
     * 前列条目是否由变数主导：变数份额过半即视为变数主导。
     * 适用条件：TopK 有总分；空集返回 false，不做主导判断。
     */
    fun isChangeLed(stats: WeightStats): Boolean {
        if (stats.topScore == null) return false
        return stats.changeShare > 0.5
    }

    /** 校验分项自洽：总分必须等于两项贡献之和，误差在浮点容差内。 */
    fun isScoreConsistent(ranked: WeightRanked): Boolean {
        val sum = ranked.changePart + ranked.strokePart
        return Math.abs(sum - ranked.score) <= 1e-9
    }

    /** TopK 内总分均值：反映前列条目整体得分水平。 */
    fun averageScore(outcome: WeightOutcome): Double {
        if (outcome.topK.isEmpty()) return 0.0
        return outcome.topK.map { it.score }.average()
    }

    /** 榜首标识：TopK 为空时返回空串占位。 */
    fun leaderId(outcome: WeightOutcome): String {
        return outcome.topK.firstOrNull()?.entry?.hexagramId ?: ""
    }

    /** 变数贡献占优的条目数：前列中变数份额过半者计数。 */
    fun changeLedCount(outcome: WeightOutcome): Int {
        return outcome.topK.count {
            val whole = it.changePart + it.strokePart
            whole > 0.0 && it.changePart / whole > 0.5
        }
    }

    /** 笔画贡献占优的条目数：与变数主导计数互为对照。 */
    fun strokeLedCount(outcome: WeightOutcome): Int {
        return outcome.topK.count {
            val whole = it.changePart + it.strokePart
            whole > 0.0 && it.strokePart / whole > 0.5
        }
    }

    /** 方案标签直取：报告层不必再做方案到文案的分支。 */
    fun schemeLabel(stats: WeightStats): String {
        return OracleboneWeightHost().schemeLabel(stats.scheme)
    }

    /** 贡献分解行清单：供报告逐条列出总分与两项来源。 */
    fun contributionRows(outcome: WeightOutcome): List<WeightContributionRow> {
        return OracleboneWeightHost().contributionRows(outcome.topK)
    }

    /** 前列条目总数直取：与 entryCount 互为印证，供校验明细长度。 */
    fun topSize(outcome: WeightOutcome): Int {
        return outcome.topK.size
    }

    /** 双项皆零的条目数：两项贡献都为零说明该目无统计信息。 */
    fun zeroEntryCount(outcome: WeightOutcome): Int {
        return outcome.topK.count { it.changePart == 0.0 && it.strokePart == 0.0 }
    }

    /** 榜首卦名：TopK 为空时返回空串占位。 */
    fun leaderName(outcome: WeightOutcome): String {
        return outcome.topK.firstOrNull()?.entry?.name ?: ""
    }

    /** TopK 内变数贡献合计：与笔画贡献合计互为对照。 */
    fun changePartTotal(outcome: WeightOutcome): Double {
        return outcome.topK.sumOf { it.changePart }
    }

    /** TopK 内笔画贡献合计：与变数贡献合计互为对照。 */
    fun strokePartTotal(outcome: WeightOutcome): Double {
        return outcome.topK.sumOf { it.strokePart }
    }

    /** 得分极差：榜首到榜尾的跨度，空 TopK 为零。 */
    fun scoreSpread(outcome: WeightOutcome): Double {
        if (outcome.topK.isEmpty()) return 0.0
        return OracleboneWeightHost().scoreRange(outcome.topK)
    }

    /** 前列标识清单：按名次排列，供报告列出榜次。 */
    fun entryIdList(outcome: WeightOutcome): List<String> {
        return OracleboneWeightHost().entryIds(outcome.topK)
    }

    /** 前三条目标识：不足三条时按实际数量返回。 */
    fun topThreeIds(outcome: WeightOutcome): List<String> {
        return entryIdList(outcome).take(3)
    }

    /** 均值：空列表返回零，避免除零。 */
    private fun avgOf(values: List<Int>): Double {
        if (values.isEmpty()) return 0.0
        return values.average()
    }

    /** 份额：总分母为零返回零，防止除零崩溃。 */
    private fun share(part: Double, whole: Double): Double {
        if (whole <= 0.0) return 0.0
        return part / whole
    }
}
