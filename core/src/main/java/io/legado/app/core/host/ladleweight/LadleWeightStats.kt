package io.legado.app.core.host.ladleweight

/**
 * 排序汇总 Stats：平均分、两段贡献合计、方案对照、零分样本计数。
 * 纯计算无状态；同一批样本重复汇总结果一致。
 */
class LadleWeightStats {

    /** 样本平均总分；空列表回落 0.0，避免除零。 */
    fun averageScore(samples: List<LadleWeightSample>, scheme: LadleWeightScheme, host: LadleWeightHost): Double {
        if (samples.isEmpty()) return 0.0
        var sum = 0.0
        for (sample in samples) sum += host.score(sample, scheme)
        return sum / samples.size
    }

    /** 容量段贡献合计：所有样本容量贡献之和，用于看整批样本更靠容量还是靠酒度。 */
    fun totalCapacityContrib(samples: List<LadleWeightSample>, scheme: LadleWeightScheme, host: LadleWeightHost): Double {
        var sum = 0.0
        for (sample in samples) sum += host.decompose(sample, scheme).capContrib
        return sum
    }

    /** 酒度段贡献合计，与 [totalCapacityContrib] 对照使用。 */
    fun totalDegreeContrib(samples: List<LadleWeightSample>, scheme: LadleWeightScheme, host: LadleWeightHost): Double {
        var sum = 0.0
        for (sample in samples) sum += host.decompose(sample, scheme).degContrib
        return sum
    }

    /**
     * 两套方案第一名分差：酒度优先方案榜首分减均衡方案榜首分。
     * 分差为正说明酒度优先把高酒度样本抬得更高；空列表回落 0.0。
     */
    fun schemeTopGap(samples: List<LadleWeightSample>, host: LadleWeightHost): Double {
        val balanced = host.topOne(samples, LadleWeightScheme.BALANCED)?.score ?: 0.0
        val degreeFirst = host.topOne(samples, LadleWeightScheme.DEGREE_FIRST)?.score ?: 0.0
        return degreeFirst - balanced
    }

    /** 统计零分样本数：非法容量与非法度数同时落零段时才记零分。 */
    fun countZeroScore(samples: List<LadleWeightSample>, scheme: LadleWeightScheme, host: LadleWeightHost): Int {
        var count = 0
        for (sample in samples) {
            if (host.score(sample, scheme) == 0.0) count += 1
        }
        return count
    }

    /** 整批样本的容量段总占比；总贡献为零时回落 0.5，标注两段平分。 */
    fun overallCapacityShare(
        samples: List<LadleWeightSample>,
        scheme: LadleWeightScheme,
        host: LadleWeightHost
    ): Double {
        val cap = totalCapacityContrib(samples, scheme, host)
        val deg = totalDegreeContrib(samples, scheme, host)
        val total = cap + deg
        return if (total > 0.0) cap / total else 0.5
    }

    /** 按容量段得分归档计数，返回四档固定顺序计数；空样本计数全零。 */
    fun countByCapacitySegment(samples: List<LadleWeightSample>, host: LadleWeightHost): Map<Double, Int> {
        val counter = HashMap<Double, Int>()
        for (seg in listOf(
            LadleWeightSegment.SCORE_ZERO,
            LadleWeightSegment.SCORE_LOW,
            LadleWeightSegment.SCORE_MID,
            LadleWeightSegment.SCORE_HIGH,
            LadleWeightSegment.SCORE_FULL
        )) counter[seg] = 0
        for (sample in samples) {
            val seg = host.capacitySegmentScore(sample.capacityMl)
            counter[seg] = (counter[seg] ?: 0) + 1
        }
        return counter
    }

    /** TopK 编号列表：委托 Host 取名次，Stats 只做汇总透传。 */
    fun topIds(samples: List<LadleWeightSample>, k: Int, scheme: LadleWeightScheme, host: LadleWeightHost): List<String> {
        return host.rankIds(samples, k, scheme)
    }

    /** 整批样本平均容量段占比；空列表回落 0.5 标注两段平分。 */
    fun averageCapacityShare(
        samples: List<LadleWeightSample>,
        scheme: LadleWeightScheme,
        host: LadleWeightHost
    ): Double {
        if (samples.isEmpty()) return 0.5
        var sum = 0.0
        for (sample in samples) {
            sum += host.decompose(sample, scheme).capShare
        }
        return sum / samples.size
    }

    /** 容量主导样本计数：容量占比严格高于酒度占比的条目数。 */
    fun countCapacityDriven(
        samples: List<LadleWeightSample>,
        scheme: LadleWeightScheme,
        host: LadleWeightHost
    ): Int {
        var count = 0
        for (sample in samples) {
            val ranked = host.decompose(sample, scheme)
            if (host.dominantSegment(ranked) == "容量主导") count += 1
        }
        return count
    }

    /** 酒度主导样本计数：与 [countCapacityDriven] 对照，持平样本两边都不计。 */
    fun countDegreeDriven(
        samples: List<LadleWeightSample>,
        scheme: LadleWeightScheme,
        host: LadleWeightHost
    ): Int {
        var count = 0
        for (sample in samples) {
            val ranked = host.decompose(sample, scheme)
            if (host.dominantSegment(ranked) == "酒度主导") count += 1
        }
        return count
    }

    /** 两套方案平均总分差：酒度优先均值减均衡均值；空列表回落 0.0。 */
    fun schemeAverageGap(samples: List<LadleWeightSample>, host: LadleWeightHost): Double {
        val balanced = averageScore(samples, LadleWeightScheme.BALANCED, host)
        val degreeFirst = averageScore(samples, LadleWeightScheme.DEGREE_FIRST, host)
        return degreeFirst - balanced
    }

    /** 零分样本占比：零分数 / 总数；空列表回落 0.0。 */
    fun zeroScoreRatio(samples: List<LadleWeightSample>, scheme: LadleWeightScheme, host: LadleWeightHost): Double {
        if (samples.isEmpty()) return 0.0
        return countZeroScore(samples, scheme, host).toDouble() / samples.size
    }

    /** 样本最高总分；空列表回落 0.0。 */
    fun maxScore(samples: List<LadleWeightSample>, scheme: LadleWeightScheme, host: LadleWeightHost): Double {
        var best = 0.0
        for (sample in samples) {
            val value = host.score(sample, scheme)
            if (value > best) best = value
        }
        return best
    }
}
