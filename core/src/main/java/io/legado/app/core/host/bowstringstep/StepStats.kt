package io.legado.app.core.host.bowstringstep

/**
 * 射程分阶台账统计层（step 包）。
 * 只聚合 [StepResult]，不重新落阶；空台账返回零值分布，不抛、不 null。
 */
class StepStats {

    /**
     * 阶次分布汇总。
     * @param distribution 五阶各自计数；INVALID 单独统计，不混入五阶
     * @param topTier 条目最多的阶；空台账返回 [StepTier.INVALID]
     * @param boundaryCount 命中边界的条目数
     * @param invalidCount 非法射程条目数
     * @param validCount 可落五阶的条目总数
     */
    data class StepSummary(
        val distribution: Map<StepTier, Int>,
        val topTier: StepTier,
        val boundaryCount: Int,
        val invalidCount: Int,
        val validCount: Int
    )

    /**
     * 单阶射程统计条目。
     * @param tier 阶名
     * @param count 该阶条目数
     * @param averageM 该阶平均射程；无条目记 0.0
     * @param maxM 该阶最大射程；无条目记 0.0
     * @param spreadM 该阶射程极差（最大减最小）；不足两条记 0.0
     */
    data class TierRangeStat(
        val tier: StepTier,
        val count: Int,
        val averageM: Double,
        val maxM: Double,
        val spreadM: Double
    )

    /**
     * 汇总整批落阶结果。分布表五阶齐备，即使计数为 0 也列名，避免报表缺档。
     */
    fun summarize(results: List<StepResult>): StepSummary {
        val distribution = StepTier.FIVE_TIERS.associateWith { tier -> results.count { it.tier == tier } }
        val invalidCount = results.count { it.tier == StepTier.INVALID }
        val boundaryCount = results.count { it.boundaryHit }
        val topTier = distribution.entries
            .maxByOrNull { it.value }
            ?.key
            ?: StepTier.INVALID
        val validCount = results.size - invalidCount
        return StepSummary(
            distribution = distribution,
            topTier = topTier,
            boundaryCount = boundaryCount,
            invalidCount = invalidCount,
            validCount = validCount
        )
    }

    /**
     * 取指定阶的全部条目。按阶名筛，供单阶复盘抽档。
     */
    fun byTier(results: List<StepResult>, tier: StepTier): List<StepResult> {
        return results.filter { it.tier == tier }
    }

    /**
     * 五阶覆盖率：已出现条目的阶数占五阶比例。
     * 空台账记 0.0；全阶都有条目记 1.0。用于判断台账射程谱是否铺满。
     */
    fun coverage(results: List<StepResult>): Double {
        val covered = StepTier.FIVE_TIERS.count { tier -> results.any { it.tier == tier } }
        return round2(covered.toDouble() / StepTier.FIVE_TIERS.size)
    }

    /**
     * 单阶射程细分统计。无条目时各数值回零，极差不足两条也记 0.0，
     * 避免在台账里出现空阶除零或负极差。
     */
    fun tierRangeStat(results: List<StepResult>, tier: StepTier): TierRangeStat {
        val items = byTier(results, tier).map { it.rangeM }
        val count = items.size
        val average = if (count == 0) 0.0 else items.sum() / count
        val max = items.maxOrNull() ?: 0.0
        val min = items.minOrNull() ?: 0.0
        val spread = if (count >= 2) max - min else 0.0
        return TierRangeStat(
            tier = tier,
            count = count,
            averageM = round3(average),
            maxM = round3(max),
            spreadM = round3(spread)
        )
    }

    /**
     * 边界命中率：命中边界条目占全部有效条目的比例。
     * 分母用有效条目，非法条目不计入命中率，否则脏数据会稀释边界参考价值。
     */
    fun boundaryRatio(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.isEmpty()) return 0.0
        return round2(valid.count { it.boundaryHit }.toDouble() / valid.size)
    }

    /**
     * 超过给定射程的条目数。阈值之下的近距条目不参与远射复盘，单列便于筛选。
     */
    fun countAbove(results: List<StepResult>, thresholdM: Double): Int {
        return results.count { it.tier != StepTier.INVALID && it.rangeM >= thresholdM }
    }

    /**
     * 非法条目原因分布。按注记文案归类计数，定位是负射程多还是脏数多。
     */
    fun invalidReasons(results: List<StepResult>): Map<String, Int> {
        val invalid = results.filter { it.tier == StepTier.INVALID }
        return invalid.groupingBy { it.reason }.eachCount()
    }

    /**
     * 有效射程中位数。脏数与负射程剔除后再排序取中；偶数条目取中间两值平均。
     * 射程分布常有远射长尾，中位数比均值更能代表典型一射，故两条都保留。
     */
    fun medianRange(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID }.map { it.rangeM }.sorted()
        if (valid.isEmpty()) return 0.0
        val mid = valid.size / 2
        return if (valid.size % 2 == 1) valid[mid] else round3((valid[mid - 1] + valid[mid]) / 2.0)
    }

    /**
     * 全部条目平均射程（含有效口径内）。空台账记 0.0；
     * 与 [validAverage] 不同，这里供整册参考，不剔除条目。
     */
    fun overallAverage(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        // 非有限值（NaN/无穷）在合计内归 0，避免脏记录把整册均值拖成 NaN/无穷；分母仍按全部条目，不剔除条目。
        val safeSum = results.sumOf { if (it.rangeM.isFinite()) it.rangeM else 0.0 }
        return round3(safeSum / results.size)
    }

    /**
     * 非法条目占比。分母为全部条目；空台账记 0.0。
     * 占比偏高说明录入或测距环节需要回查，而不是分阶口径出错。
     */
    fun invalidRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return round2(results.count { it.tier == StepTier.INVALID }.toDouble() / results.size)
    }

    /**
     * 整册跨阶次数：委托执行层按输入次序统计相邻换阶，统计层不另立一套比较口径。
     */
    fun transitionCount(results: List<StepResult>): Int {
        return StepHost().transitionCount(results)
    }

    /** 五阶总数：固定五档，导出供表头校验阶数是否齐全 */
    fun tierTotal(): Int = StepTier.FIVE_TIERS.size

    /**
     * 指定阶条目数。按阶名直取计数，供台账单阶抽档时先看规模。
     */
    fun countInTier(results: List<StepResult>, tier: StepTier): Int {
        return results.count { it.tier == tier }
    }

    /**
     * 全册有效射程极差：最远减最近。不足两条有效条目记 0.0，
     * 极差反映一射谱的散布宽窄，与覆盖率互补看。
     */
    fun overallSpread(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID }.map { it.rangeM }
        if (valid.size < 2) return 0.0
        return round3((valid.maxOrNull() ?: 0.0) - (valid.minOrNull() ?: 0.0))
    }

    /**
     * 五阶注记表：阶名与区间文案成对列出，台账表头直接取用。
     */
    fun tierLabels(): List<Pair<StepTier, String>> {
        return StepTier.FIVE_TIERS.map { tier ->
            tier to "${tier.label}阶 ${tier.lowerBoundM}–${tier.upperBoundM} 米"
        }
    }

    /** 两位修约：覆盖率、命中率只需要百分比量级，多写小数是噪声 */
    private fun round2(value: Double): Double {
        return Math.round(value * 100.0) / 100.0
    }

    /** 三位修约：射程细分统计保留到厘米量级 */
    private fun round3(value: Double): Double {
        return Math.round(value * 1000.0) / 1000.0
    }
}
