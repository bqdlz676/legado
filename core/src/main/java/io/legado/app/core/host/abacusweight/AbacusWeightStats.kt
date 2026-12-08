package io.legado.app.core.host.abacusweight

/**
 * 排序结果统计：累计榜单条数、方案分布、总分均值、贡献拆分合计、
 * 榜首总分均值。
 *
 * 口径：只统计成功榜单；错误榜单计入提交次数但不进分数均值。
 */
class AbacusWeightStats {

    private var submissions: Int = 0
    private var successCount: Int = 0
    private var errorCount: Int = 0
    private val schemeCount: MutableMap<String, Int> = mutableMapOf()
    private var rankedTotal: Int = 0
    private var totalScoreSum: Double = 0.0
    private var rangeContribSum: Double = 0.0
    private var precisionContribSum: Double = 0.0
    private var topScoreSum: Double = 0.0
    private var topScoreCount: Int = 0

    /** 记录一次排序结果。
     *  为什么错误榜单也计 submissions：提交成功率是调度质量指标，
     *  分母必须含全部提交；分数类合计只收成功条目。 */
    fun record(result: AbacusWeightResult) {
        submissions += 1
        if (result.ok) {
            successCount += 1
            schemeCount[result.scheme.name] = (schemeCount[result.scheme.name] ?: 0) + 1
            rankedTotal += result.allRanked.size
            result.allRanked.forEach { ranked ->
                totalScoreSum += ranked.total
                rangeContribSum += ranked.rangeContrib
                precisionContribSum += ranked.precisionContrib
            }
            if (result.allRanked.isNotEmpty()) {
                topScoreSum += result.allRanked.first().total
                topScoreCount += 1
            }
        } else {
            errorCount += 1
        }
    }

    /**
     * 批量记录：逐条委托 [record]。
     * 为什么不另写批量口径：逐条走同一校验与合计路径，避免批量分支漏计错误提交。
     */
    fun recordAll(results: List<AbacusWeightResult>) {
        results.forEach { record(it) }
    }

    /** 成功率：成功提交 / 全部提交；空账回落 0.0。 */
    fun successRate(): Double {
        if (submissions == 0) return 0.0
        return successCount.toDouble() / submissions.toDouble()
    }

    /**
     * 上榜器具总数（跨多次提交累计）。
     * 为什么只累计成功条目：错误榜单回落空表，计入条数会虚增上榜规模。
     */
    fun rankedTotalCount(): Int = rankedTotal

    /** 单条平均总分：总分合计 / 上榜条数；无条目回落 0.0。 */
    fun averageTotalScore(): Double {
        if (rankedTotal == 0) return 0.0
        return totalScoreSum / rankedTotal.toDouble()
    }

    /** 量程贡献占比：量程贡献合计 / 两项贡献合计；无条目回落 0.0。 */
    fun rangeContribShare(): Double {
        val denom = rangeContribSum + precisionContribSum
        if (denom <= 0.0) return 0.0
        return rangeContribSum / denom
    }

    /** 平均榜首总分：各次榜首总分均值；无成功榜单回落 0.0。 */
    fun averageTopScore(): Double {
        if (topScoreCount == 0) return 0.0
        return topScoreSum / topScoreCount.toDouble()
    }

    /** 指定方案的提交次数；未出现回落 0。 */
    fun countOfScheme(scheme: AbacusWeightScheme): Int {
        return schemeCount[scheme.name] ?: 0
    }

    /**
     * 方案分布不可变快照。
     * 为什么返回拷贝：内部可变表不外露，防止统计被外部累加或清空后口径漂移。
     */
    fun schemeDistribution(): Map<String, Int> = schemeCount.toMap()

    /**
     * 导出只读快照。
     * 为什么快照与累计状态分离：注记层只读数，不能借引用回写内部计数，口径在统计侧收口。
     */
    fun snapshot(): AbacusWeightStatsSnapshot {
        return AbacusWeightStatsSnapshot(
            submissions = submissions,
            successCount = successCount,
            errorCount = errorCount,
            successRate = successRate(),
            rankedTotal = rankedTotal,
            averageTotalScore = averageTotalScore(),
            rangeContribShare = rangeContribShare(),
            averageTopScore = averageTopScore(),
            schemeDistribution = schemeCount.toMap()
        )
    }

    /**
     * 清空累计：复位所有计数与合计。
     * 为什么方案表也要清：换一批样本重计时，旧方案占比残留会污染新批次分布。
     */
    fun reset() {
        submissions = 0
        successCount = 0
        errorCount = 0
        schemeCount.clear()
        rankedTotal = 0
        totalScoreSum = 0.0
        rangeContribSum = 0.0
        precisionContribSum = 0.0
        topScoreSum = 0.0
        topScoreCount = 0
    }

    /**
     * 合并另一统计：合计项相加，方案分布按名累加。
     * 为什么方案按名归并：跨批次同方案次数要叠到同一键下，不能各占一条。
     */
    fun merge(other: AbacusWeightStats) {
        submissions += other.submissions
        successCount += other.successCount
        errorCount += other.errorCount
        rankedTotal += other.rankedTotal
        totalScoreSum += other.totalScoreSum
        rangeContribSum += other.rangeContribSum
        precisionContribSum += other.precisionContribSum
        topScoreSum += other.topScoreSum
        topScoreCount += other.topScoreCount
        other.schemeCount.forEach { (name, c) ->
            schemeCount[name] = (schemeCount[name] ?: 0) + c
        }
    }
}

/** 统计只读快照：字段全部为 val。 */
data class AbacusWeightStatsSnapshot(
    val submissions: Int,
    val successCount: Int,
    val errorCount: Int,
    val successRate: Double,
    val rankedTotal: Int,
    val averageTotalScore: Double,
    val rangeContribShare: Double,
    val averageTopScore: Double,
    val schemeDistribution: Map<String, Int>
) {
    /**
     * 是否空账。
     * 为什么以提交次数为准：一次错误提交也算有账，不能因分数合计为零就判空。
     */
    fun isEmpty(): Boolean = submissions == 0

    /** 提交最多的方案名；空账回落空串。 */
    fun dominantScheme(): String {
        if (schemeDistribution.isEmpty()) return ""
        return schemeDistribution.entries.maxByOrNull { it.value }?.key ?: ""
    }
}
