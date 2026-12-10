package io.legado.app.core.host.pileweight

import io.legado.app.core.host.pileweight.PileWeightScheme.BALANCED
import io.legado.app.core.host.pileweight.PileWeightScheme.DENSITY_FIRST

/**
 * Stats：排序结果汇总与方案对比。
 * 纯函数、幂等；空列表返回全零汇总，不抛异常。
 */
class PileWeightStats {

    /**
     * 汇总入口。
     * 先按给定方案出排序，再分别用均衡与绒密优先两套方案重算均分，
     * schemeDelta 为绒密优先均分减均衡均分；schemeRankFlip 为两套方案名次变动条数。
     */
    fun summarize(samples: List<PileWeightSample>, scheme: PileWeightScheme): PileWeightSummary {
        if (samples.isEmpty()) {
            return emptySummary()
        }

        val host = PileWeightHost()
        val main = host.rank(samples, PileWeightConfig(scheme, samples.size))
        if (!main.ok) {
            // 主方案校验未过（如含 NaN 或 ±无穷），汇总按空态兜底，错误口径由 Host 结果承载。
            return PileWeightSummary(
                sampleCount = samples.size,
                meanScore = 0.0,
                maxScore = 0.0,
                minScore = 0.0,
                topIds = emptyList(),
                aboveMeanCount = 0,
                meanYieldShare = 0.0,
                meanDensityShare = 0.0,
                scoreSpread = 0.0,
                shareBalance = 0.0,
                monotonic = false,
                topKSize = 0,
                schemeDelta = 0.0,
                schemeRankFlip = 0
            )
        }

        val scores = main.allRanked.map { it.score }
        val mean = scores.average()
        val max = scores.maxOrNull() ?: 0.0
        val min = scores.minOrNull() ?: 0.0
        // 前列样号取排序结果前三位；不足三条时按实际条数返回。
        val topIds = main.allRanked.take(3).map { it.id }
        // 高于均值的样本条数；均值为零时常值序列不计入，避免边界误判。
        val aboveMean = if (mean > 0.0) scores.count { it > mean } else 0
        // 双段平均占比：产量段与绒密段各自取均值，两段均值和约等于 1，供复核权重取向。
        val meanYieldShare = main.allRanked.map { it.yieldShare }.average()
        val meanDensityShare = main.allRanked.map { it.densityShare }.average()
        val spread = host.scoreSpread(main)
        val balance = host.shareBalance(main)
        val monotonic = host.isDescending(main)
        val topKSize = main.topK.size

        val balancedMean = meanOf(host, samples, BALANCED)
        val densityMean = meanOf(host, samples, DENSITY_FIRST)
        val delta = densityMean - balancedMean
        val flip = host.schemeRankFlipCount(samples)

        return PileWeightSummary(
            sampleCount = samples.size,
            meanScore = mean,
            maxScore = max,
            minScore = min,
            topIds = topIds,
            aboveMeanCount = aboveMean,
            meanYieldShare = meanYieldShare,
            meanDensityShare = meanDensityShare,
            scoreSpread = spread,
            shareBalance = balance,
            monotonic = monotonic,
            topKSize = topKSize,
            schemeDelta = delta,
            schemeRankFlip = flip
        )
    }

    /** 单方案均分：复用 Host 排序结果取均值；方案失效时返回 0，不影响主汇总。 */
    private fun meanOf(host: PileWeightHost, samples: List<PileWeightSample>, scheme: PileWeightScheme): Double {
        val result = host.rank(samples, PileWeightConfig(scheme, samples.size))
        if (!result.ok) return 0.0
        return result.allRanked.map { it.score }.average()
    }

    /** 空态兜底：计数、均值、前列、扰动全部为零或空。 */
    private fun emptySummary(): PileWeightSummary {
        return PileWeightSummary(
            sampleCount = 0,
            meanScore = 0.0,
            maxScore = 0.0,
            minScore = 0.0,
            topIds = emptyList(),
            aboveMeanCount = 0,
            meanYieldShare = 0.0,
            meanDensityShare = 0.0,
            scoreSpread = 0.0,
            shareBalance = 0.0,
            monotonic = false,
            topKSize = 0,
            schemeDelta = 0.0,
            schemeRankFlip = 0
        )
    }
}
