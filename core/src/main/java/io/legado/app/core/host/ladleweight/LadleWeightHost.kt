package io.legado.app.core.host.ladleweight

/**
 * 排序后条目：总分 + 容量段贡献 + 酒度段贡献 + 两段占比。
 * 贡献分解用于回答“这条样本靠容量还是靠酒度排上来的”，占比之和为 1（非零分时）。
 */
data class LadleWeightRanked(
    val id: String,
    val rank: Int,
    val score: Double,
    /** 容量段贡献 = 容量权重 × 容量段得分。 */
    val capContrib: Double,
    /** 酒度段贡献 = 酒度权重 × 酒度段得分。 */
    val degContrib: Double,
    /** 容量段占比：贡献 / 总分；总分零分时回落 0。 */
    val capShare: Double,
    /** 酒度段占比：贡献 / 总分；总分零分时回落 0。 */
    val degShare: Double,
    val capSegment: Double,
    val degSegment: Double
)

/**
 * 双权重排序 Host。
 * 为什么先分段再加权：原始容量跨度大（毫升到升）、度数跨度小，直接相乘会被量级
 * 压垮；先各自映射到 [0,1] 段得分，再按方案权重合成，两套方案口径才可比。
 * 适用条件：样本容量与度数均为有限数；非法值回落零分后排在末位。
 */
class LadleWeightHost {

    /** 容量段得分：按毫升四档映射；非有限或非正回落零分。 */
    fun capacitySegmentScore(capacityMl: Double): Double {
        if (!capacityMl.isFinite() || capacityMl <= 0.0) return LadleWeightSegment.SCORE_ZERO
        return when {
            capacityMl < LadleWeightSegment.CAP_LOW -> LadleWeightSegment.SCORE_LOW
            capacityMl < LadleWeightSegment.CAP_MID -> LadleWeightSegment.SCORE_MID
            capacityMl < LadleWeightSegment.CAP_HIGH -> LadleWeightSegment.SCORE_HIGH
            else -> LadleWeightSegment.SCORE_FULL
        }
    }

    /**
     * 酒度段得分：五阶映射到 0.2 步进；负值 / 非有限回落零分。
     * 边界归属与分阶包一致：左闭右开，4.0 归浆、10.0 归酤、18.0 归醇、28.0 归酎。
     */
    fun degreeSegmentScore(degree: Double): Double {
        if (!degree.isFinite() || degree < 0.0) return LadleWeightSegment.SCORE_ZERO
        return when {
            degree < LadleWeightSegment.DEG_JIANG_BOUND -> LadleWeightSegment.DEG_LI
            degree < LadleWeightSegment.DEG_GU_BOUND -> LadleWeightSegment.DEG_JIANG
            degree < LadleWeightSegment.DEG_CHUN_BOUND -> LadleWeightSegment.DEG_GU
            degree < LadleWeightSegment.DEG_ZHOU_BOUND -> LadleWeightSegment.DEG_CHUN
            else -> LadleWeightSegment.DEG_ZHOU
        }
    }

    /** 合成总分：权重 × 段得分之和；两段权重在方案内写死。 */
    fun score(sample: LadleWeightSample, scheme: LadleWeightScheme): Double {
        val capSeg = capacitySegmentScore(sample.capacityMl)
        val degSeg = degreeSegmentScore(sample.degree)
        return scheme.capacityWeight * capSeg + scheme.degreeWeight * degSeg
    }

    /** 逐条贡献分解；总分零时占比回落零，避免除零产生 NaN 穿透。 */
    fun decompose(sample: LadleWeightSample, scheme: LadleWeightScheme): LadleWeightRanked {
        val capSeg = capacitySegmentScore(sample.capacityMl)
        val degSeg = degreeSegmentScore(sample.degree)
        val capContrib = scheme.capacityWeight * capSeg
        val degContrib = scheme.degreeWeight * degSeg
        val total = capContrib + degContrib
        val capShare = if (total > 0.0) capContrib / total else 0.0
        val degShare = if (total > 0.0) degContrib / total else 0.0
        return LadleWeightRanked(
            id = sample.id,
            rank = 0,
            score = total,
            capContrib = capContrib,
            degContrib = degContrib,
            capShare = capShare,
            degShare = degShare,
            capSegment = capSeg,
            degSegment = degSeg
        )
    }

    /**
     * 排序并取 TopK：总分降序，同分按编号升序保证结果稳定可复现；
     * k 小于 1 按 1 处理，k 大于样本数则返回全部；空列表返回空列表，不抛异常。
     */
    fun rank(samples: List<LadleWeightSample>, k: Int, scheme: LadleWeightScheme): List<LadleWeightRanked> {
        if (samples.isEmpty()) return emptyList()
        val decomposed = samples.map { decompose(it, scheme) }
        val sorted = decomposed.sortedWith(compareByDescending<LadleWeightRanked> { it.score }.thenBy { it.id })
        val effectiveK = when {
            k < 1 -> 1
            k > sorted.size -> sorted.size
            else -> k
        }
        return sorted.take(effectiveK).mapIndexed { index, item -> item.copy(rank = index + 1) }
    }

    /** 取方案下第一名；空列表返回 null 由调用方判空，其余条目经 [rank] 取得。 */
    fun topOne(samples: List<LadleWeightSample>, scheme: LadleWeightScheme): LadleWeightRanked? {
        return rank(samples, 1, scheme).firstOrNull()
    }

    /**
     * 主导段判定：容量占比高于酒度占比记容量主导，反之为酒度主导，相等为持平。
     * 零分样本两段占比均为 0，归为持平，不强行判给某一段。
     */
    fun dominantSegment(item: LadleWeightRanked): String {
        return when {
            item.score == 0.0 -> "两段持平"
            item.capShare > item.degShare -> "容量主导"
            item.degShare > item.capShare -> "酒度主导"
            else -> "两段持平"
        }
    }

    /** TopK 编号列表：只回编号按名次排列，便于注记表列名次而不带分解细节。 */
    fun rankIds(samples: List<LadleWeightSample>, k: Int, scheme: LadleWeightScheme): List<String> {
        return rank(samples, k, scheme).map { it.id }
    }

    /** 筛出零分样本：保持入参原序；空列表返回空列表。 */
    fun zeroScoreSamples(samples: List<LadleWeightSample>, scheme: LadleWeightScheme): List<LadleWeightSample> {
        return samples.filter { score(it, scheme) == 0.0 }
    }

    /**
     * 单样本方案分差：酒度优先方案分减均衡方案分。
     * 差值为正说明该样本更吃酒度权重；两套方案权重在枚举内写死，差值口径稳定。
     */
    fun schemeScoreGap(sample: LadleWeightSample): Double {
        val balanced = score(sample, LadleWeightScheme.BALANCED)
        val degreeFirst = score(sample, LadleWeightScheme.DEGREE_FIRST)
        return degreeFirst - balanced
    }

    /** 样本在两套方案下的得分对照，供 Stats 做方案横向比较。 */
    fun schemeScores(sample: LadleWeightSample): Map<LadleWeightScheme, Double> {
        return mapOf(
            LadleWeightScheme.BALANCED to score(sample, LadleWeightScheme.BALANCED),
            LadleWeightScheme.DEGREE_FIRST to score(sample, LadleWeightScheme.DEGREE_FIRST)
        )
    }
}
