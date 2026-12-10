package io.legado.app.core.host.relaystep

/**
 * 传递阶批量统计：汇总一批公文的落阶分布与平均阶次。
 * 独立成层的原因：单件定级在 Host，批量形态在 Stats；
 * 上层要看“这批里急件占几成”时复用本层，不反向污染单件逻辑。
 */
data class StepBatchStats(
    val total: Int,
    val validCount: Int,
    val countsByTier: Map<RelayTier, Int>,
    val percentByTier: Map<RelayTier, Double>,
    val averageRank: Double,
    val fastestTier: RelayTier?,
    val slowestTier: RelayTier?,
    val expressCount: Int
)

/** 相邻两件的阶次流转：升阶、降阶、持平各计多少，用于观察批次内紧迫度起伏。 */
data class TierFlow(
    val up: Int,
    val down: Int,
    val flat: Int
)

object RelayStepStats {

    /**
     * 汇总一批落阶结果。
     * 非法结果（code 非 OK）计入 total 但不计入 validCount，
     * 避免坏单把平均阶次拉偏；占比按有效件数折算。
     */
    fun summarize(results: List<StepResult>): StepBatchStats {
        val valid = results.filter { it.isOk }
        val total = results.size
        val validCount = valid.size

        val counts = mutableMapOf<RelayTier, Int>()
        for (tier in RelayTier.values()) {
            counts[tier] = 0
        }
        for (result in valid) {
            counts[result.tier] = (counts[result.tier] ?: 0) + 1
        }

        val percent = mutableMapOf<RelayTier, Double>()
        for ((tier, count) in counts) {
            percent[tier] = if (validCount > 0) count.toDouble() / validCount * 100.0 else 0.0
        }

        val avgRank = if (validCount > 0) {
            valid.map { it.rank }.sum().toDouble() / validCount
        } else {
            0.0
        }

        val fastest = valid.maxByOrNull { it.rank }?.tier
        val slowest = valid.minByOrNull { it.rank }?.tier
        val express = counts[RelayTier.FEIQI] ?: 0

        return StepBatchStats(
            total = total,
            validCount = validCount,
            countsByTier = counts,
            percentByTier = percent,
            averageRank = avgRank,
            fastestTier = fastest,
            slowestTier = slowest,
            expressCount = express
        )
    }

    /** 占比合计校验：正常情况下五阶百分比之和应等于 100，供自检兜底。 */
    fun percentSum(stats: StepBatchStats): Double = stats.percentByTier.values.sum()

    /** 急件及以上（急脚、金字牌、飞骑）件数，用于运力调度预警。 */
    fun urgentCount(stats: StepBatchStats): Int {
        var sum = 0
        for (tier in listOf(RelayTier.JIJIAO, RelayTier.JINZIPAI, RelayTier.FEIQI)) {
            sum += stats.countsByTier[tier] ?: 0
        }
        return sum
    }

    /** 件数最多的阶；空批次回 null，由上层决定兜底展示。 */
    fun heaviestTier(stats: StepBatchStats): RelayTier? {
        if (stats.validCount == 0) return null
        return stats.countsByTier.entries.maxByOrNull { it.value }?.key
    }

    /** 按件数从多到少排出阶次序列，供运力排班表直接落位。 */
    fun tierRanking(stats: StepBatchStats): List<RelayTier> =
        stats.countsByTier.entries.sortedByDescending { it.value }.map { it.key }

    /** 急件占有效件数的百分比；无有效件记 0。 */
    fun urgentShare(stats: StepBatchStats): Double {
        if (stats.validCount == 0) return 0.0
        return urgentCount(stats).toDouble() / stats.validCount * 100.0
    }

    /**
     * 相邻件阶次流转统计。
     * 只比较有效结果；无效件打断流转链，前后不配对，避免坏单污染升降阶判断。
     */
    fun flow(results: List<StepResult>): TierFlow {
        val valid = results.filter { it.isOk }
        var up = 0
        var down = 0
        var flat = 0
        for (i in 1 until valid.size) {
            val prev = valid[i - 1].rank
            val curr = valid[i].rank
            when {
                curr > prev -> up += 1
                curr < prev -> down += 1
                else -> flat += 1
            }
        }
        return TierFlow(up = up, down = down, flat = flat)
    }

    /** 平均标准时限：按各阶件数加权，估算这批公文的整体应达时长。 */
    fun weightedSla(stats: StepBatchStats): Double {
        if (stats.validCount == 0) return 0.0
        var sum = 0.0
        for ((tier, count) in stats.countsByTier) {
            sum += tier.standardHours * count
        }
        return sum / stats.validCount
    }

    /** 件数最少的有效阶；空批次回 null。 */
    fun lightestTier(stats: StepBatchStats): RelayTier? {
        if (stats.validCount == 0) return null
        return stats.countsByTier.entries.minByOrNull { it.value }?.key
    }

    /** 按阶次从慢到快排出件数看板，供调度界面逐阶落位。 */
    fun loadBoard(stats: StepBatchStats): List<Pair<RelayTier, Int>> =
        RelayTier.values().map { tier -> tier to (stats.countsByTier[tier] ?: 0) }

    /** 批次内阶次极差：最快阶 rank 减慢阶 rank，反映紧迫度跨度。 */
    fun rankSpan(stats: StepBatchStats): Int {
        if (stats.fastestTier == null || stats.slowestTier == null) return 0
        return stats.fastestTier.rank - stats.slowestTier.rank
    }

    /** 单件是否属于急件及以上，口径与 urgentCount 一致。 */
    fun isUrgent(tier: RelayTier): Boolean =
        tier == RelayTier.JIJIAO || tier == RelayTier.JINZIPAI || tier == RelayTier.FEIQI

    /** 取指定阶件数，缺阶记 0，供看板单格读取。 */
    fun tierCount(stats: StepBatchStats, tier: RelayTier): Int =
        stats.countsByTier[tier] ?: 0

    /** 全部阶次按 rank 升序返回，供看板固定列序使用。 */
    fun orderedTiers(): List<RelayTier> = RelayTier.values().toList()

    /** 阶次中文显示名直取枚举，避免界面另建一份名次到译名的映射。 */
    fun displayName(tier: RelayTier): String = tier.displayName
}
