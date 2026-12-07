package io.legado.app.core.host.winnowingstep

/**
 * 脱粒净度 Stats：统计一批落阶结果的阶计数、占比与主力阶。
 * 空批返回全零确定对象；占比分母为全批样本数，含兜底归属条目，不另行剔除。
 */
class WinnowingStepStats {

    /** 全阶计数骨架：五阶先置零，保证 Map 遍历永远拿到五个键，缺阶也不漏显示。 */
    private fun zeroCounts(): Map<StepGrade, Int> {
        return StepGrade.values().associateWith { 0 }
    }

    /** 计数汇总：逐条按 grade 累加；同一样本只计一次，重复调用结果一致。 */
    fun tally(results: List<StepResult>): StepTally {
        val counts = zeroCounts().toMutableMap()
        for (r in results) {
            counts[r.grade] = (counts[r.grade] ?: 0) + 1
        }
        val total = results.size
        val ratios = counts.mapValues { (_, v) ->
            if (total == 0) 0.0 else v.toDouble() / total.toDouble()
        }
        return StepTally(total = total, counts = counts, ratios = ratios)
    }

    /** 单阶占比查询：空批返回 0，避免外层除零。 */
    fun ratioOf(tally: StepTally, grade: StepGrade): Double {
        return tally.ratios[grade] ?: 0.0
    }

    /** 主力阶：计数最高的阶；并列时取枚举中更粗的一阶，保证结果确定可复现。 */
    fun topGrade(tally: StepTally): StepGrade? {
        if (tally.total == 0) return null
        return StepGrade.values().maxByOrNull { tally.counts[it] ?: 0 }
    }

    /** 达标计数：达到给定阶及以上的样本数；阶序按枚举粗细排列，便于设门槛。 */
    fun countAtLeast(results: List<StepResult>, threshold: StepGrade): Int {
        val thresholdIndex = StepGrade.values().indexOf(threshold)
        return results.count { StepGrade.values().indexOf(it.grade) >= thresholdIndex }
    }

    /** 平均净度：只对有限值取算术平均；NaN 样本跳过，避免污染均值。 */
    fun averagePurity(results: List<StepResult>): Double {
        val finite = results.map { it.purityPct }.filter { !it.isNaN() && !it.isInfinite() }
        if (finite.isEmpty()) return 0.0
        return finite.average()
    }

    /** 达标率：达到筛净及以上的样本占比；空批记 0。 */
    fun cleanRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return countAtLeast(results, StepGrade.CLEAN).toDouble() / results.size.toDouble()
    }

    /** 阶序分布表：从粗到细输出计数，供报表按固定列序呈现。 */
    fun orderedCounts(results: List<StepResult>): List<Pair<StepGrade, Int>> {
        val tally = tally(results)
        return StepGrade.values().map { it to (tally.counts[it] ?: 0) }
    }

    /** 待提升条数：毛谷与粗扬合计，即还需再走风选/筛网的批次量。 */
    fun upgradePotentialCount(results: List<StepResult>): Int {
        return results.count { it.grade == StepGrade.ROUGH || it.grade == StepGrade.COARSE }
    }

    /** 精选率：精选阶占全批比例；空批记 0，口径与达标率一致。 */
    fun premiumRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.grade == StepGrade.PREMIUM }.toDouble() / results.size.toDouble()
    }

    /** 中位净度：有限值排序取中位；NaN 样本已在 averagePurity 同款口径下剔除。 */
    fun medianPurity(results: List<StepResult>): Double {
        val finite = results.map { it.purityPct }.filter { !it.isNaN() && !it.isInfinite() }
        if (finite.isEmpty()) return 0.0
        val sorted = finite.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 现存最粗阶：列表中索引最小的阶；空批返回 null。 */
    fun lowestPresentGrade(results: List<StepResult>): StepGrade? {
        return results.minByOrNull { StepGrade.values().indexOf(it.grade) }?.grade
    }

    /** 现存最细阶：列表中索引最大的阶；空批返回 null。 */
    fun highestPresentGrade(results: List<StepResult>): StepGrade? {
        return results.maxByOrNull { StepGrade.values().indexOf(it.grade) }?.grade
    }

    /** 报表行：五阶固定输出，计数与占比取自 tally，缺阶补零不缺列。 */
    fun reportRows(results: List<StepResult>): List<GradeReportRow> {
        val tally = tally(results)
        return StepGrade.values().map { grade ->
            GradeReportRow(
                grade = grade,
                label = grade.label,
                count = tally.counts[grade] ?: 0,
                ratio = tally.ratios[grade] ?: 0.0
            )
        }
    }

    /** 标准测量条数：净度落在 [0,100] 的样本数；与兜底归属条目分开统计。 */
    fun standardCount(results: List<StepResult>): Int {
        return results.count { !it.purityPct.isNaN() && it.purityPct in 0.0..100.0 }
    }

    /** 按阶分组：同一条结果只进一组，Map 键为五阶，缺阶对应空列表。 */
    fun groupByGrade(results: List<StepResult>): Map<StepGrade, List<StepResult>> {
        return StepGrade.values().associateWith { grade ->
            results.filter { it.grade == grade }
        }
    }

    /** 低于给定阶的条数：阶序在阈值之前的样本合计，用于定位待返工群体。 */
    fun countBelow(results: List<StepResult>, threshold: StepGrade): Int {
        val thresholdIndex = StepGrade.values().indexOf(threshold)
        return results.count { StepGrade.values().indexOf(it.grade) < thresholdIndex }
    }

    /** 待提升率：毛谷加粗扬占全批比例；空批记 0，与待提升条数配套使用。 */
    fun upgradePotentialRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return upgradePotentialCount(results).toDouble() / results.size.toDouble()
    }

    /** 毛谷占比：最粗阶占全批比例；空批记 0，用于盯最落后群体。 */
    fun roughRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.grade == StepGrade.ROUGH }.toDouble() / results.size.toDouble()
    }

    /** 筛净及以上条数：与 cleanRatio 配套，报表同时取条数与比例。 */
    fun cleanCount(results: List<StepResult>): Int {
        return countAtLeast(results, StepGrade.CLEAN)
    }
}
