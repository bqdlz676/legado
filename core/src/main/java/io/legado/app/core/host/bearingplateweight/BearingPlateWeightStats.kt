package io.legado.app.core.host.bearingplateweight

/**
 * 排序结果统计：累计榜单条数、方案分布、总分均值、贡献拆分合计、
 * 榜首总分均值。
 *
 * 口径：只统计成功榜单；错误榜单计入提交次数但不进分数均值。
 */
class BearingPlateWeightStats {

    private var submissions: Int = 0
    private var successCount: Int = 0
    private var errorCount: Int = 0
    private val schemeCount: MutableMap<String, Int> = mutableMapOf()
    private var rankedTotal: Int = 0
    private var totalScoreSum: Double = 0.0
    private var densityContribSum: Double = 0.0
    private var errorContribSum: Double = 0.0
    private var topScoreSum: Double = 0.0
    private var topScoreCount: Int = 0

    /** 记录一次排序结果。
     *  为什么错误榜单也计 submissions：提交成功率是调度质量指标，
     *  分母必须含全部提交；分数类合计只收成功条目。 */
    fun record(result: BearingPlateWeightResult) {
        submissions += 1
        if (result.ok) {
            successCount += 1
            schemeCount[result.scheme.name] =
                (schemeCount[result.scheme.name] ?: 0) + 1
            rankedTotal += result.allRanked.size
            result.allRanked.forEach { ranked ->
                totalScoreSum += ranked.total
                densityContribSum += ranked.densityContrib
                errorContribSum += ranked.errorContrib
            }
            if (result.allRanked.isNotEmpty()) {
                topScoreSum += result.allRanked.first().total
                topScoreCount += 1
            }
        } else {
            errorCount += 1
        }
    }

    /** 批量记录：逐条委托 [record]。 */
    fun recordAll(results: List<BearingPlateWeightResult>) {
        results.forEach { record(it) }
    }

    /** 成功率：成功提交 / 全部提交；空账回落 0.0。 */
    fun successRate(): Double {
        if (submissions == 0) return 0.0
        return successCount.toDouble() / submissions.toDouble()
    }

    /** 上榜盘片总数（跨多次提交累计）。 */
    fun rankedTotalCount(): Int = rankedTotal

    /** 单条平均总分：总分合计 / 上榜条数；无条目回落 0.0。 */
    fun averageTotalScore(): Double {
        if (rankedTotal == 0) return 0.0
        return totalScoreSum / rankedTotal.toDouble()
    }

    /** 密度贡献占比：密度贡献合计 / 两项贡献合计；无条目回落 0.0。 */
    fun densityContribShare(): Double {
        val denom = densityContribSum + errorContribSum
        if (denom <= 0.0) return 0.0
        return densityContribSum / denom
    }

    /** 平均榜首总分：各次榜首总分均值；无成功榜单回落 0.0。 */
    fun averageTopScore(): Double {
        if (topScoreCount == 0) return 0.0
        return topScoreSum / topScoreCount.toDouble()
    }

    /** 指定方案的提交次数；未出现回落 0。 */
    fun countOfScheme(scheme: BearingPlateWeightScheme): Int {
        return schemeCount[scheme.name] ?: 0
    }

    /** 方案分布不可变快照。 */
    fun schemeDistribution(): Map<String, Int> = schemeCount.toMap()

    /** 导出只读快照。 */
    fun snapshot(): BearingPlateWeightStatsSnapshot {
        return BearingPlateWeightStatsSnapshot(
            submissions = submissions,
            successCount = successCount,
            errorCount = errorCount,
            successRate = successRate(),
            rankedTotal = rankedTotal,
            averageTotalScore = averageTotalScore(),
            densityContribShare = densityContribShare(),
            averageTopScore = averageTopScore(),
            schemeDistribution = schemeCount.toMap()
        )
    }

    /** 清空累计：复位所有计数与合计。 */
    fun reset() {
        submissions = 0
        successCount = 0
        errorCount = 0
        schemeCount.clear()
        rankedTotal = 0
        totalScoreSum = 0.0
        densityContribSum = 0.0
        errorContribSum = 0.0
        topScoreSum = 0.0
        topScoreCount = 0
    }

    /** 合并另一统计：合计项相加，方案分布按名累加。 */
    fun merge(other: BearingPlateWeightStats) {
        submissions += other.submissions
        successCount += other.successCount
        errorCount += other.errorCount
        rankedTotal += other.rankedTotal
        totalScoreSum += other.totalScoreSum
        densityContribSum += other.densityContribSum
        errorContribSum += other.errorContribSum
        topScoreSum += other.topScoreSum
        topScoreCount += other.topScoreCount
        other.schemeCount.forEach { (name, c) ->
            schemeCount[name] = (schemeCount[name] ?: 0) + c
        }
    }
}

/** 统计只读快照：字段全部为 val。 */
data class BearingPlateWeightStatsSnapshot(
    val submissions: Int,
    val successCount: Int,
    val errorCount: Int,
    val successRate: Double,
    val rankedTotal: Int,
    val averageTotalScore: Double,
    val densityContribShare: Double,
    val averageTopScore: Double,
    val schemeDistribution: Map<String, Int>
) {
    companion object {
        /** 空账快照：字段全零，分布表为空。 */
        val Empty: BearingPlateWeightStatsSnapshot = BearingPlateWeightStatsSnapshot(
            submissions = 0,
            successCount = 0,
            errorCount = 0,
            successRate = 0.0,
            rankedTotal = 0,
            averageTotalScore = 0.0,
            densityContribShare = 0.0,
            averageTopScore = 0.0,
            schemeDistribution = emptyMap()
        )
    }

    /** 是否空账。 */
    fun isEmpty(): Boolean = submissions == 0

    /** 提交最多的方案名；空账回落空串。 */
    fun dominantScheme(): String {
        if (schemeDistribution.isEmpty()) return ""
        return schemeDistribution.entries.maxByOrNull { it.value }?.key ?: ""
    }
}
