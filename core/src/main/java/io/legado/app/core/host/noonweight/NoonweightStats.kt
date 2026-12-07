package io.legado.app.core.host.noonweight

/**
 * 加权结果统计：汇总总分、榜首贡献占比，并对账贡献百分比之和是否回到 100。
 * 统计只读排序结果，不重新计算得分。
 */

/** 权重统计结果；百分比口径与 WeightItem 一致，0..100。 */
data class WeightStats(
    val entryCount: Int,
    val totalScore: Double,
    val averageScore: Double,
    val top1SharePct: Double,
    val schemeLabel: String,
    val contributionSumPct: Double,
    val balanced: Boolean,
    val concentrated: Boolean,
) {
    companion object {
        /** 空结果兜底：计数 0、总分 0、占比 0，字段非空。 */
        fun empty(scheme: WeightScheme): WeightStats = WeightStats(
            entryCount = 0,
            totalScore = 0.0,
            averageScore = 0.0,
            top1SharePct = 0.0,
            schemeLabel = scheme.display,
            contributionSumPct = 0.0,
            balanced = false,
            concentrated = false,
        )
    }
}

/** 统计计算器：对 WeightResult 做二次汇总与对账。 */
class NoonweightStats {

    /** 集中度阈值：榜首占比超过 60% 视为权重集中，界面可据此弱化其余段。 */
    private companion object {
        const val CONCENTRATION_THRESHOLD = 60.0
    }

    /**
     * 汇总排序结果。
     * 对账口径：总分大于 0 时，各条贡献百分比之和应≈100；总分 0 时不强行判平衡。
     */
    fun summarize(result: WeightResult): WeightStats {
        if (!result.isOk) return WeightStats.empty(result.scheme)

        val shareSum = result.items.sumOf { it.contributionPct }
        val top1 = result.topK.firstOrNull()?.contributionPct ?: 0.0
        val average = if (result.items.isEmpty()) 0.0
        else result.totalScore / result.items.size.toDouble()
        val balanced = if (result.totalScore > 0.0) {
            // 浮点求和允许极小误差，容差 1e-6 个百分点，避免把正常舍入误判成错账。
            kotlin.math.abs(shareSum - 100.0) < 1e-6
        } else {
            true
        }
        val concentrated = top1 >= CONCENTRATION_THRESHOLD

        return WeightStats(
            entryCount = result.items.size,
            totalScore = result.totalScore,
            averageScore = average,
            top1SharePct = top1,
            schemeLabel = result.scheme.display,
            contributionSumPct = shareSum,
            balanced = balanced,
            concentrated = concentrated,
        )
    }

    /** 榜首得分占总分比例；总分为 0 时回 0。 */
    fun top1Ratio(stats: WeightStats): Double {
        if (stats.totalScore <= 0.0) return 0.0
        return stats.top1SharePct / 100.0
    }

    /** 除榜首外其余贡献合计：用于核对 TopK 与全量分解是否互补。 */
    fun restSharePct(stats: WeightStats): Double =
        (100.0 - stats.top1SharePct).coerceAtLeast(0.0)

    /** 权重是否分散：未越过集中度阈值即记分散。 */
    fun isDiverse(stats: WeightStats): Boolean = !stats.concentrated

    /** 平均每条贡献百分比：100 / 条目数，条目为 0 回 0。 */
    fun averageSharePct(stats: WeightStats): Double =
        if (stats.entryCount == 0) 0.0 else 100.0 / stats.entryCount

    /** TopK 之外的条目数：全量减 TopK，供判断是否需要展开全表。 */
    fun restEntryCount(result: WeightResult): Int =
        if (!result.isOk) 0 else result.items.size - result.topK.size

    /** 总分是否为零：所有条目零分时总分为 0，贡献分解不再有意义。 */
    fun totalVanished(stats: WeightStats): Boolean = stats.totalScore <= 0.0

    /** 榜首是否高于平均份额：高于 100/条目数才算突出；无条目回否。 */
    fun top1AboveAverage(stats: WeightStats): Boolean {
        if (stats.entryCount == 0) return false
        return stats.top1SharePct > averageSharePct(stats)
    }

    /** 贡献分解是否对账平衡：复用 balanced 标志，外部直接读。 */
    fun isBalanced(stats: WeightStats): Boolean = stats.balanced

    /** 当前是否双权重方案：按展示文案比对，避免上层再持有枚举。 */
    fun schemeIsDual(stats: WeightStats): Boolean =
        stats.schemeLabel == WeightScheme.DUAL.display

    /** 条目平均得分快照：复用 averageScore，外部直接读。 */
    fun averageScore(stats: WeightStats): Double = stats.averageScore

    /** 榜首是否有正贡献：零分榜首说明整批无有效贡献。 */
    fun topScorePositive(stats: WeightStats): Boolean = stats.top1SharePct > 0.0
}
