package io.legado.app.core.host.pugmillstep

/**
 * 密度分阶批次统计：统计各阶占比与众数阶，并注记密度区间与相邻升降档次数。
 * 设计约束：空列表返回全零确定对象；占比以有效条数为分母，非法项不拉低占比。
 */

/**
 * 批次统计结果。
 * @param total 入参总条数；@param valid 有效落阶条数；@param invalid 非法条数。
 * @param counts 各阶 key 到条数；@param ratios 各阶 key 到占比（0–1）。
 * @param majority 众数阶 key；并列时取阶序靠前的一阶；无有效件时为 null。
 * @param minDensity 有效件最小密度；@param maxDensity 有效件最大密度；@param meanDensity 有效件平均密度。
 * @param transitions 相邻两件有效且换阶的次数；用于注记批次装填是否反复跳动。
 */
data class StepStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val counts: Map<String, Int>,
    val ratios: Map<String, Double>,
    val majority: String?,
    val minDensity: Double,
    val maxDensity: Double,
    val meanDensity: Double,
    val transitions: Int
)

/**
 * 统计计算器：无状态，逐条复用 Host 落阶口径。
 */
class PugmillStepStatsCalculator {

    /**
     * 汇总入口：先批量落阶，再按阶聚合。
     * 为什么先落阶后聚合：保证统计边界归属与单点判定同一套规则，不另写比较逻辑。
     */
    fun summarize(densities: List<Double>): StepStats {
        // 空态兜底：counts 与 ratios 给五阶零值，极值与均值为零，majority 为 null。
        if (densities.isEmpty()) {
            val zeroCounts = StepTier.entries.associate { it.key to 0 }
            return StepStats(0, 0, 0, zeroCounts, zeroCounts.mapValues { 0.0 }, null, 0.0, 0.0, 0.0, 0)
        }

        val host = PugmillStepHost()
        val results = host.classifyAll(densities)

        var validCount = 0
        var invalidCount = 0
        var densitySum = 0.0
        var densityMin = Double.POSITIVE_INFINITY
        var densityMax = 0.0
        var transitions = 0
        var previousTier: StepTier? = null
        val counts = StepTier.entries.associate { it.key to 0 }.toMutableMap()

        for (result in results) {
            val tier = result.tier
            if (tier == null) {
                // 非法条目：只计数，不进各阶占比，也不参与升降档统计。
                invalidCount += 1
                previousTier = null
            } else {
                validCount += 1
                counts[tier.key] = counts.getValue(tier.key) + 1
                densitySum += result.density
                if (result.density < densityMin) densityMin = result.density
                if (result.density > densityMax) densityMax = result.density
                // 换档判定：上一件有效且阶不同才计一次；非法件打断序列，不跨件比较。
                if (previousTier != null && previousTier != tier) transitions += 1
                previousTier = tier
            }
        }

        // 占比以有效条数为分母；无有效件时各阶占比与极值为零，避免除零与残留无穷大。
        val ratios = if (validCount > 0) {
            counts.mapValues { (_, c) -> c.toDouble() / validCount }
        } else {
            counts.mapValues { 0.0 }
        }
        val meanDensity = if (validCount > 0) densitySum / validCount else 0.0
        val minDensity = if (validCount > 0) densityMin else 0.0

        // 众数阶：取条数最大者；并列时枚举序靠前优先，结果稳定可复现。
        val majority = when (validCount) {
            0 -> null
            else -> StepTier.entries.maxByOrNull { counts.getValue(it.key) }?.key
        }

        return StepStats(
            total = densities.size,
            valid = validCount,
            invalid = invalidCount,
            counts = counts,
            ratios = ratios,
            majority = majority,
            minDensity = minDensity,
            maxDensity = densityMax,
            meanDensity = meanDensity,
            transitions = transitions
        )
    }

    /**
     * 统计指定阶的占比；阶不存在或无有效件时返回零。
     * 适用条件：外部按阶名回查批次结构，口径与 summarize 一致。
     */
    fun ratioOf(stats: StepStats, tier: StepTier): Double {
        return stats.ratios[tier.key] ?: 0.0
    }

    /** 有效率：合法落阶占总条数之比；空批返回零。 */
    fun validRate(stats: StepStats): Double {
        return if (stats.total > 0) stats.valid.toDouble() / stats.total else 0.0
    }

    /**
     * 批次跨度：最大密度减最小密度；跨度大表示装填松紧不一，需复核排窑。
     * 无有效件时返回零。
     */
    fun spread(stats: StepStats): Double {
        return (stats.maxDensity - stats.minDensity).coerceAtLeast(0.0)
    }

    /** 指定阶条数；阶未出现返回零，口径与 counts 表一致。 */
    fun countOf(stats: StepStats, tier: StepTier): Int {
        return stats.counts[tier.key] ?: 0
    }

    /** 众数阶占有效件之比；无有效件返回零。 */
    fun majorityRatio(stats: StepStats): Double {
        if (stats.majority == null || stats.valid == 0) return 0.0
        return (stats.counts[stats.majority] ?: 0).toDouble() / stats.valid
    }

    /** 是否全体同阶：有效件非零且只落在一个阶；空批记为否。 */
    fun isUnanimous(stats: StepStats): Boolean {
        return stats.valid > 0 && stats.counts.values.count { it > 0 } == 1
    }

    /** 密度区间文字注记：最小到最大；无有效件记“无有效件”。 */
    fun rangeText(stats: StepStats): String {
        if (stats.valid == 0) return "无有效件"
        return "${stats.minDensity}–${stats.maxDensity}"
    }

    /** 非法率：非法件占总条数之比；空批返回零。 */
    fun invalidRatio(stats: StepStats): Double {
        return if (stats.total > 0) stats.invalid.toDouble() / stats.total else 0.0
    }

    /**
     * 换档频率：换档次数除以相邻有效件对数；不足两件记零。
     * 适用条件：频率高说明排窑松紧反复，需复核装窑顺序。
     */
    fun transitionRate(stats: StepStats): Double {
        val pairs = stats.valid - 1
        if (pairs <= 0) return 0.0
        return stats.transitions.toDouble() / pairs
    }

    /** 本批出现过的阶名集合；空批返回空集。 */
    fun tierLabelSet(stats: StepStats): Set<String> {
        return stats.counts.filterValues { it > 0 }.keys
    }
}
