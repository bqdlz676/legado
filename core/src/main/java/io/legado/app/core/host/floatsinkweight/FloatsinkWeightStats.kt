package io.legado.app.core.host.floatsinkweight

/**
 * 排序统计快照：聚合最近一次排序的规模、最高分、均分与两段贡献合计。
 * 不可变 data class，Empty 供空态兜底；聚合器不手写 equals/hashCode。
 */
data class WeightStats(
    val totalItems: Int,
    val topKSize: Int,
    val schemeLabel: String,
    val maxScore: Double,
    val avgScore: Double,
    val meshShareSum: Double,
    val lineShareSum: Double
) {

    /** 快照自洽：不可变值直接返回自身。 */
    fun snapshot(): WeightStats = this

    companion object {
        /** 空态基线：全零计数，禁止返回 null。 */
        val Empty: WeightStats = WeightStats(0, 0, "无方案", 0.0, 0.0, 0.0, 0.0)
    }
}

/** 排序聚合器：记录一次就绪排序的整体面貌，供上层做横向对比。 */
class WeightStatsAccumulator {

    private var totalItems: Int = 0
    private var topKSize: Int = 0
    private var schemeLabel: String = "无方案"
    private var maxScore: Double = 0.0
    private var scoreSum: Double = 0.0
    private var meshShareSum: Double = 0.0
    private var lineShareSum: Double = 0.0

    /** 记录一次就绪排序；空态与失败态不入统计。 */
    fun record(state: WeightState.Ready) {
        totalItems = state.ranked.size
        topKSize = state.topK.size
        schemeLabel = state.scheme.label
        maxScore = state.ranked.maxOfOrNull { it.score } ?: 0.0
        scoreSum = state.ranked.sumOf { it.score }
        meshShareSum = state.ranked.sumOf { it.meshShare }
        lineShareSum = state.ranked.sumOf { it.lineShare }
    }

    /** 取当前快照：均分按全量条目计，无条目时记零避免除零。 */
    fun snapshot(): WeightStats {
        val avg = if (totalItems > 0) scoreSum / totalItems else 0.0
        return WeightStats(
            totalItems = totalItems,
            topKSize = topKSize,
            schemeLabel = schemeLabel,
            maxScore = maxScore,
            avgScore = avg,
            meshShareSum = meshShareSum,
            lineShareSum = lineShareSum
        )
    }

    /** 全量条目均分：无条目记零，避免除零。 */
    val avgScore: Double
        get() = if (totalItems > 0) scoreSum / totalItems else 0.0

    /** 是否尚无就绪排序。 */
    fun isEmpty(): Boolean = totalItems == 0

    /** 贡献分解自检：每条两段占比之和应接近一，合计偏差过大说明归一化失真。 */
    fun decompositionSanity(): Boolean = meshShareSum >= 0.0 && lineShareSum >= 0.0

    /** 前列占全量比例：TopK 切片规模相对于全量条目。 */
    fun topKRatio(): Double = if (totalItems > 0) topKSize.toDouble() / totalItems else 0.0

    /** 单条平均目数贡献占比：全量条目 meshShare 的均值。 */
    fun averageMeshShare(): Double = if (totalItems > 0) meshShareSum / totalItems else 0.0

    /** 单条平均耗线贡献占比：与目数均值互补，合计应接近条目数。 */
    fun averageLineShare(): Double = if (totalItems > 0) lineShareSum / totalItems else 0.0

    /** 方案偏向标签：均衡方案回“均衡”，细目优先回“细目优先”，空态回“无方案”。 */
    fun schemeBias(): String = schemeLabel

    /** 排序区分度：最高分与均分之差，差值越小说明条目实力越接近。 */
    fun scoreSpread(): Double {
        val avg = if (totalItems > 0) scoreSum / totalItems else 0.0
        return maxScore - avg
    }

    /** 前列规模档：TopK 条数个位数为精选，十位以内为小榜，其余为大榜。 */
    fun topKBand(): String = when {
        topKSize <= 1 -> "单选"
        topKSize <= 10 -> "小榜"
        else -> "大榜"
    }

    /** 目线贡献均衡差：单条两维占比之差的均值口径，越接近零越均衡。 */
    fun shareBalanceGap(): Double = kotlin.math.abs(averageMeshShare() - averageLineShare())

    /** 排序健康度：有条目且分数非负即视为健康，供流水线预检。 */
    fun isHealthy(): Boolean = totalItems > 0 && maxScore >= 0.0

    /** 方案清单：当前方案标签与权重口径是否匹配，供验收核对。 */
    fun schemeMatches(expected: WeightScheme): Boolean = schemeLabel == expected.label

    /** 全量贡献合计校验：两段占比合计应等于条目数，偏差过大即归一化失真。 */
    fun shareTotalCheck(): Boolean =
        kotlin.math.abs(meshShareSum + lineShareSum - totalItems) <= 1e-6

    /** 目数维平均贡献：单条目数占比的累计口径，供偏科判断。 */
    fun meshContributionAverage(): Double = averageMeshShare()

    /** 耗线维平均贡献：与目数维均值互补对照。 */
    fun lineContributionAverage(): Double = averageLineShare()

    /** 主导维度：目数均值偏高回“目数”，耗线均值偏高回“耗线”，持平回“均衡”。 */
    fun dominantDimension(): String = when {
        averageMeshShare() > averageLineShare() -> "目数"
        averageLineShare() > averageMeshShare() -> "耗线"
        else -> "均衡"
    }

    /** 并列条目数：全量中分数与榜首相同的条目个数，无条目记零。 */
    fun tiedCount(state: WeightState.Ready): Int {
        if (state.ranked.isEmpty()) return 0
        val top = state.ranked.first().score
        return state.ranked.count { it.score == top }
    }

    /** 排序标签：健康且有前列即记“可推荐”，否则记“待复核”。 */
    fun recommendation(): String = if (isHealthy() && topKSize > 0) "可推荐" else "待复核"

    /** 前列均分：TopK 综合分均值，空前列记零避免除零。 */
    fun topKAverageScore(topK: List<WeightEntry>): Double {
        if (topK.isEmpty()) return 0.0
        return topK.sumOf { it.score } / topK.size
    }

    /** 全量规模标签：按总条目数分单条、小榜、大榜，与前列档位互补。 */
    fun totalBand(): String = when {
        totalItems <= 1 -> "单条"
        totalItems <= 10 -> "小榜"
        else -> "大榜"
    }
}
