package io.legado.app.core.host.inkstickweight

// 排行批次统计主机：只汇总合法排行结果；空结果各量记零值占位。
object InkstickweightStats {

    // 汇总结果：含总分均值、极值与两项贡献均值；空表不返 null。
    data class WeightSummary(
        val rowCount: Int,
        val schemeLabel: String,
        val avgTotal: Double,
        val maxTotal: Double,
        val minTotal: Double,
        val avgConcPart: Double,
        val avgAmountPart: Double,
        val topId: String,
        val idOrder: List<String>
    )

    // 汇总入口：从排行结果取行，求总分与两项贡献的均值、极值。
    fun summarize(outcome: RankOutcome): WeightSummary {
        val rows = outcome.rows
        if (rows.isEmpty()) {
            return WeightSummary(0, outcome.scheme.label, 0.0, 0.0, 0.0, 0.0, 0.0, WeightConstants.EMPTY_TOP_ID, emptyList())
        }
        val totals = rows.map { it.contribution.total }
        val avgTotal = totals.average()
        val avgConc = rows.map { it.contribution.concPart }.average()
        val avgAmount = rows.map { it.contribution.amountPart }.average()
        val top = rows.first().sample.id
        return WeightSummary(
            rows.size,
            outcome.scheme.label,
            avgTotal,
            totals.max(),
            totals.min(),
            avgConc,
            avgAmount,
            top,
            rows.map { it.sample.id }
        )
    }

    // 名次连续性：行名次必须从 1 起逐行加一；供校验排序出口未跳号。
    fun ranksAreSequential(rows: List<RankedRow>): Boolean {
        return rows.mapIndexed { index, row -> row.rank == index + 1 }.all { it }
    }

    // 总分是否单调不增：降序排序出口的自检；空表记真。
    fun totalsAreNonIncreasing(rows: List<RankedRow>): Boolean {
        for (i in 1 until rows.size) {
            if (rows[i].contribution.total > rows[i - 1].contribution.total) return false
        }
        return true
    }

    // 单条贡献占比：浓度项占总分比例；总分 0 记 0，避免除零。
    fun concShare(row: RankedRow): Double {
        val total = row.contribution.total
        if (total <= 0.0) return 0.0
        return row.contribution.concPart / total
    }

    // 墨量项占比：与浓度占比互补；总分 0 记 0。
    fun amountShare(row: RankedRow): Double {
        val total = row.contribution.total
        if (total <= 0.0) return 0.0
        return row.contribution.amountPart / total
    }

    // 榜首得分：空表记 0。
    fun topScore(outcome: RankOutcome): Double {
        return outcome.rows.firstOrNull()?.contribution?.total ?: 0.0
    }

    // 两套方案榜首差：分别取榜首总分相减；任一空表记 0。
    fun topScoreGap(balanced: RankOutcome, darkPrior: RankOutcome): Double {
        val left = topScore(balanced)
        val right = topScore(darkPrior)
        return left - right
    }

    // 榜首是否领先均值：榜首总分不低于整表均值时记真；空表记假。
    fun topIsAboveAverage(outcome: RankOutcome): Boolean {
        val summary = summarize(outcome)
        if (summary.rowCount == 0) return false
        return summary.maxTotal >= summary.avgTotal
    }

    // 按 id 取排行行：未命中返 null，供清单按编号回查名次。
    fun rowById(outcome: RankOutcome, id: String): RankedRow? {
        return outcome.rows.firstOrNull { it.sample.id == id }
    }

    // 浓度项平均占比：整表浓度贡献除以总分；空表记 0。
    fun avgConcShare(outcome: RankOutcome): Double {
        if (outcome.rows.isEmpty()) return 0.0
        return outcome.rows.map { concShare(it) }.average()
    }

    // 墨量项平均占比：与浓度占比互补；空表记 0。
    fun avgAmountShare(outcome: RankOutcome): Double {
        if (outcome.rows.isEmpty()) return 0.0
        return outcome.rows.map { amountShare(it) }.average()
    }

    // 排行行编号清单：按名次顺序输出，供报表核对顺序出口。
    fun idOrder(outcome: RankOutcome): List<String> {
        return outcome.rows.map { it.sample.id }
    }
}
