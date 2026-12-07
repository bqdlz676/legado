package io.legado.app.core.host.shopfrontstep

/**
 * 市集层级批量汇总：统计各阶归属条数与占比，识别本批主导层级。
 *
 * 失败条目单独计数，不摊入任何一阶；空批返回全零占位，不抛异常。
 */
data class StepBatchSummary(
    /** 输入总条数（含失败）。 */
    val count: Int,
    /** 落阶成功条数。 */
    val okCount: Int,
    /** 落阶失败条数。 */
    val failCount: Int,
    /** 各阶归属条数，键为阶序 1–5，未出现的阶记 0。 */
    val tierCounts: Map<Int, Int>,
    /** 各阶占成功样本的比例，键为阶序 1–5。 */
    val tierRatios: Map<Int, Double>,
    /** 主导层级（条数最多者；并列时取阶序更高者），无成功样本时为 null。 */
    val dominant: MarketTier?
)

/** 汇总计算器：纯函数，不修改入参。 */
object ShopfrontstepStats {

    /** 空批占位：计数全零、占比全零、主导层级为 null。 */
    val EMPTY: StepBatchSummary = StepBatchSummary(
        count = 0,
        okCount = 0,
        failCount = 0,
        tierCounts = emptyMap(),
        tierRatios = emptyMap(),
        dominant = null
    )

    /**
     * 遍历落阶结果：成功样本按阶序累计，失败样本只计失败。
     * 占比以成功样本为分母；无成功样本时占比表为空，避免除零。
     */
    fun summarize(results: List<StepOutcome>): StepBatchSummary {
        if (results.isEmpty()) {
            return EMPTY
        }
        var ok = 0
        var fail = 0
        val counts = HashMap<Int, Int>()
        for (tier in MarketTier.entries) {
            counts[tier.rank] = 0
        }
        for (result in results) {
            when (result) {
                is StepOutcome.Ok -> {
                    ok += 1
                    val rank = result.result.tier.rank
                    counts[rank] = (counts[rank] ?: 0) + 1
                }
                is StepOutcome.Fail -> fail += 1
            }
        }
        if (ok == 0) {
            return EMPTY.copy(count = results.size, failCount = fail)
        }
        val ratios = HashMap<Int, Double>()
        for ((rank, value) in counts) {
            ratios[rank] = value.toDouble() / ok
        }
        val dominant = pickDominant(counts)
        return StepBatchSummary(
            count = results.size,
            okCount = ok,
            failCount = fail,
            tierCounts = counts,
            tierRatios = ratios,
            dominant = dominant
        )
    }

    /**
     * 选主导层级：条数最多；并列时取阶序更高者。
     * 就高并列规则与 Host 落阶口径一致，避免汇总与判定互相打架。
     */
    private fun pickDominant(counts: Map<Int, Int>): MarketTier? {
        var bestRank = 0
        var bestCount = -1
        for (tier in MarketTier.entries) {
            val value = counts[tier.rank] ?: 0
            if (value > bestCount || (value == bestCount && tier.rank > bestRank)) {
                bestCount = value
                bestRank = tier.rank
            }
        }
        return MarketTier.ofRank(bestRank)?.takeIf { bestCount > 0 }
    }

    /** 高阶（州市及以上）条数：供快速判断一批市集的城市级别结构。 */
    fun highTierCount(summary: StepBatchSummary): Int {
        var total = 0
        for (tier in MarketTier.entries) {
            if (tier.rank >= 4) {
                total += summary.tierCounts[tier.rank] ?: 0
            }
        }
        return total
    }

    /** 某阶占比查询：未出现的阶返回 0，不返回 null。 */
    fun ratioOf(summary: StepBatchSummary, tier: MarketTier): Double =
        summary.tierRatios[tier.rank] ?: 0.0

    /** 某阶条数查询：未出现返回 0。 */
    fun countOf(summary: StepBatchSummary, tier: MarketTier): Int =
        summary.tierCounts[tier.rank] ?: 0

    /**
     * 批次层级跨度：成功样本中最高阶减最低阶。
     * 跨度为 0 说明整批同级；跨度越大越不能用单一均值概括这批市集。
     */
    fun spread(results: List<StepOutcome>): StepSpread {
        var min = Int.MAX_VALUE
        var max = 0
        var any = false
        for (result in results) {
            if (result is StepOutcome.Ok) {
                any = true
                val rank = result.result.tier.rank
                min = minOf(min, rank)
                max = maxOf(max, rank)
            }
        }
        if (!any) {
            return StepSpread(0, 0, 0)
        }
        return StepSpread(min, max, max - min)
    }

    /** 高阶占比：州市及以上条数 / 成功条数；无成功样本返回 0。 */
    fun highTierRatio(summary: StepBatchSummary): Double {
        if (summary.okCount == 0) {
            return 0.0
        }
        return highTierCount(summary).toDouble() / summary.okCount
    }

    /** 低阶条数：村集与镇市合计，供对照批次是否以下层市集为主。 */
    fun lowTierCount(summary: StepBatchSummary): Int {
        var total = 0
        for (tier in MarketTier.entries) {
            if (tier.rank <= 2) {
                total += summary.tierCounts[tier.rank] ?: 0
            }
        }
        return total
    }
}
