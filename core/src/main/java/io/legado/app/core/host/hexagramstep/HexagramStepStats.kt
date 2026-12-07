package io.legado.app.core.host.hexagramstep

/**
 * 卦阶切分（step）统计层：汇总各阶爻数、覆盖率与主落阶。
 * 为什么覆盖率单独成项：位序越界的条目不应计入阶内分布，先剔出再算占比，
 * 否则非法位会拉低各阶比率造成误统。适用条件：入参为任意 StepOutcome。
 */
class HexagramStepStats {

    /** 汇总结果：总位序、有效位序、各阶计数、主落阶与覆盖率。 */
    data class StepStats(
        /** 输入位序总数。 */
        val totalPositions: Int,

        /** 合法位序数。 */
        val validPositions: Int,

        /** 阶序号到爻数的分布表。 */
        val perStage: Map<Int, Int>,

        /** 爻数最多的阶序号；无有效位时为空。 */
        val dominantStage: Int?,

        /** 合法位序占总位序的比率，空序列为零。 */
        val coverage: Double
    )

    /** 由 Host 出参汇总；错误态下分布为空，主落阶置空。 */
    fun summarize(outcome: StepOutcome): StepStats {
        val total = outcome.placements.size
        val valid = outcome.placements.count { it.isValid }
        val perStage = outcome.stageCounts
        val dominant = perStage.maxByOrNull { it.value }?.key

        return StepStats(
            totalPositions = total,
            validPositions = valid,
            perStage = perStage,
            dominantStage = dominant,
            coverage = ratio(valid, total)
        )
    }

    /**
     * 各阶覆盖是否均衡：任一阶占有效位序过半即视为集中，否则视为分散。
     * 适用条件：已有有效位序；空样本返回 false，不做集中度判断。
     */
    fun isConcentrated(stats: StepStats): Boolean {
        if (stats.validPositions == 0) return false
        val maxCount = stats.perStage.values.maxOrNull() ?: 0
        return maxCount * 2 > stats.validPositions
    }

    /** 校验分布自洽：各阶计数之和必须等于有效位序数，不等说明落阶有漏。 */
    fun isCountConsistent(stats: StepStats): Boolean {
        return stats.perStage.values.sum() == stats.validPositions
    }

    /** 各阶占有效位序的份额表：份额只在有效位内分摊，越界位不进分母。 */
    fun perStageShare(stats: StepStats): Map<Int, Double> {
        if (stats.validPositions == 0) return emptyMap()
        return stats.perStage.mapValues { (_, count) -> count.toDouble() / stats.validPositions }
    }

    /** 按阶序号取阶名；序号越界返回占位文本，供报告兜底。 */
    fun stageTitle(stats: StepStats, stageIndex: Int): String {
        val stage = HexagramStage.values().firstOrNull { it.index == stageIndex }
        return stage?.title ?: "未知阶"
    }

    /**
     * 阶间离散度：各阶份额与均值之差的平方和，值越大分布越散。
     * 适用条件：已有有效位序；空样本返回零，不做离散判断。
     */
    fun dispersion(stats: StepStats): Double {
        if (stats.validPositions == 0) return 0.0
        val share = perStageShare(stats)
        val mean = 1.0 / StepConvention.STAGE_COUNT
        return share.values.sumOf { (it - mean) * (it - mean) }
    }

    /** 越界位占总位序的比率：越高说明录入位序失真越多。 */
    fun invalidRatio(stats: StepStats): Double {
        if (stats.totalPositions == 0) return 0.0
        val invalid = stats.totalPositions - stats.validPositions
        return invalid.toDouble() / stats.totalPositions
    }

    /** 各阶计数按爻数降序排列：报告前列主落阶，后列稀疏阶。 */
    fun orderedStageCounts(stats: StepStats): List<Pair<Int, Int>> {
        return stats.perStage.toList().sortedByDescending { it.second }
    }

    /** 覆盖等级：满覆盖、部分覆盖、空样本三档，供界面层做分级提示。 */
    fun coverageGrade(stats: StepStats): String = when {
        stats.totalPositions == 0 -> "空样本"
        stats.coverage >= 1.0 -> "满覆盖"
        else -> "部分覆盖"
    }

    /** 主落阶名：无有效位序时返回占位文本。 */
    fun dominantStageTitle(stats: StepStats): String {
        val key = stats.dominantStage ?: return "未知阶"
        return stageTitle(stats, key)
    }

    /** 逐阶覆盖行：含未命中阶位（计数零），报告不缺阶。 */
    fun coverageRows(stats: StepStats): List<StageCoverage> {
        return HexagramStage.values().map { stage ->
            StageCoverage(
                stageIndex = stage.index,
                title = stage.title,
                count = stats.perStage[stage.index] ?: 0,
                share = shareOf(stats, stage.index)
            )
        }
    }

    /** 命中最少的阶序号；无有效位序时返回空。 */
    fun leastOccupiedStage(stats: StepStats): Int? {
        if (stats.validPositions == 0) return null
        return stats.perStage.minByOrNull { it.value }?.key
    }

    /** 是否五阶均有落位：全命中说明结构覆盖完整，缺阶则分布不全。 */
    fun allStagesHit(stats: StepStats): Boolean {
        return stats.perStage.size == StepConvention.STAGE_COUNT
    }

    /** 各阶计数清单：阶名配爻数，按阶序号排列。 */
    fun stageCountRows(stats: StepStats): List<Pair<String, Int>> {
        return HexagramStage.values().map { stage ->
            stage.title to (stats.perStage[stage.index] ?: 0)
        }
    }

    /** 阶位汇总一句话：覆盖等级加主落阶，供报告头直接引用。 */
    fun summaryText(stats: StepStats): String {
        val grade = coverageGrade(stats)
        val dominant = dominantStageTitle(stats)
        return "$grade，主落阶 $dominant"
    }

    /** 未命中阶数：五阶中有几阶没有落位，缺阶越多覆盖越不全。 */
    fun emptyStageCount(stats: StepStats): Int {
        return StepConvention.STAGE_COUNT - stats.perStage.size
    }

    /** 全部阶名清单：按阶序号排列，供报告表头与图例使用。 */
    fun stageTitles(): List<String> {
        return HexagramStage.values().map { it.title }
    }

    /** 单阶份额：分母为零返回零。 */
    private fun shareOf(stats: StepStats, stageIndex: Int): Double {
        if (stats.validPositions == 0) return 0.0
        val count = stats.perStage[stageIndex] ?: 0
        return count.toDouble() / stats.validPositions
    }

    /** 安全比率：分母为零返回零，避免除零。 */
    private fun ratio(part: Int, whole: Int): Double {
        if (whole <= 0) return 0.0
        return part.toDouble() / whole
    }
}
