package io.legado.app.core.host.sidehallstep

/**
 * 层阶批次汇总：把落阶结果聚合成层级计数、层级均值与异常占比，纯函数无副作用。
 * 适用条件：空批次返回全零汇总对象；兜底与强制条目计入对应层级，但单独标记为非标准。
 */
data class StepStats(
    val sourceCount: Int,
    val standardCount: Int,
    val abnormalCount: Int,
    val abnormalRatio: Double,
    val standardRatio: Double,
    val forcedCount: Int,
    val nanCount: Int,
    val negativeCount: Int,
    val boundaryHitCount: Int,
    val tierCounts: List<StepTierCount>,
    val tierMeans: List<StepTierMean>,
    val tierSummaries: List<StepTierSummary>,
    val trend: TierTrend
)

class SidehallStepStats {

    private val host = SidehallStepHost()

    /**
     * 汇总入口：输入为高度与落阶结果的配对列表，保证均值口径与判定口径同源。
     */
    fun summarize(pairs: List<Pair<Double, StepResult>>): StepStats {
        val results = pairs.map { it.second }
        // 标准条目与异常条目分流：异常含负高兜底、非数兜底与人工强制三类
        val standard = results.count { it.code == StepCode.OK }
        val abnormal = results.size - standard
        // 结论码细分：强制、非数、负高分别计数，便于定位异常来源
        val forced = results.count { it.code == StepCode.OK_FORCED }
        val nan = results.count { it.code == StepCode.ERR_NAN }
        val negative = results.count { it.code == StepCode.WARN_NEGATIVE }
        // 边界命中：高度贴在阶边上的条目数，反映等值归属样本量
        val boundaryHits = pairs.count { host.isBoundaryHeight(it.first) }
        // 层级计数：五档逐档统计，空档也列条以便对照
        val tierCounts = StepTier.values().map { tier ->
            StepTierCount(tier, results.count { it.tier == tier })
        }
        // 层级均值：按档位归集原始高度取算术均值，空档记 0.0
        val tierMeans = StepTier.values().map { tier ->
            val heights = pairs.filter { it.second.tier == tier }.map { it.first }
            StepTierMean(tier, averageOf(heights))
        }
        // 层级汇总：一档内数量、均值、最低与最高高度，空档极值记 0.0
        val tierSummaries = StepTier.values().map { tier ->
            val heights = pairs.filter { it.second.tier == tier }.map { it.first }
            StepTierSummary(
                tier = tier,
                count = heights.size,
                meanHeight = averageOf(heights),
                minHeight = heights.minOrNull() ?: 0.0,
                maxHeight = heights.maxOrNull() ?: 0.0
            )
        }
        // 层级趋势：按档序序数求均值与极差，反映批次台基整体抬升程度
        val ordinals = results.map { it.tier.ordinalIndex }
        val trend = TierTrend(
            meanOrdinal = if (ordinals.isEmpty()) 0.0 else ordinals.average(),
            minOrdinal = ordinals.minOrNull() ?: 0,
            maxOrdinal = ordinals.maxOrNull() ?: 0,
            spread = (ordinals.maxOrNull() ?: 0) - (ordinals.minOrNull() ?: 0)
        )
        return StepStats(
            sourceCount = pairs.size,
            standardCount = standard,
            abnormalCount = abnormal,
            abnormalRatio = ratioOf(abnormal, pairs.size),
            standardRatio = ratioOf(standard, pairs.size),
            forcedCount = forced,
            nanCount = nan,
            negativeCount = negative,
            boundaryHitCount = boundaryHits,
            tierCounts = tierCounts,
            tierMeans = tierMeans,
            tierSummaries = tierSummaries,
            trend = trend
        )
    }

    /** 均值兜底：空列表返回 0.0，避免除零 */
    private fun averageOf(values: List<Double>): Double =
        if (values.isEmpty()) 0.0 else values.sum() / values.size

    /** 占比兜底：总数为零时返回 0.0，避免除零 */
    private fun ratioOf(part: Int, total: Int): Double =
        if (total == 0) 0.0 else part.toDouble() / total
}
