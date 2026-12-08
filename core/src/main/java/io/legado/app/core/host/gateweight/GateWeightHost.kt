package io.legado.app.core.host.gateweight

import kotlin.math.min

/**
 * 墙段双权重排序宿主。
 * 口径：按墙高与墙厚双权重算段位排序，输出 TopK 与贡献分解；
 * 两套权重方案可切，非法输入返回错误码与确定空结果，不抛异常。
 */
object GateWeightHost {

    /** 错误码 0：排序成功，top 列表可信。 */
    const val ERR_OK = 0

    /** 错误码 1：待排列表为空，无从打分。 */
    const val ERR_EMPTY = 1

    /** 错误码 2：含非法段（空 id、非有限高度/厚度、负高度或负厚度）。 */
    const val ERR_INVALID_SEGMENT = 2

    /** 错误码 3：TopK 小于 1，上榜数非法。 */
    const val ERR_TOPK_INVALID = 3

    /** 已登记权重方案表：权重和为 1，保证两套方案分数量级可比。 */
    val SCHEMES: List<WeightScheme> = listOf(
        WeightScheme(SCHEME_HEIGHT_FIRST, 0.7, 0.3),
        WeightScheme(SCHEME_BALANCED, 0.5, 0.5)
    )

    /** 按方案名取方案；查不到时回落高权重方案，不返回 null。 */
    fun schemeByName(name: String): WeightScheme =
        SCHEMES.firstOrNull { it.name == name } ?: SCHEMES.first()

    /** 已登记方案数：两套权重可切，数量以此为准。 */
    fun schemeCount(): Int = SCHEMES.size

    /** 兜底方案：方案名解析失败时回落的默认方案。 */
    fun defaultScheme(): WeightScheme = SCHEMES.first()

    /** 归一化截断到 [0,1]：NaN 或 ±Inf 记零分，负值记零分，超基准记满分。 */
    private fun clamp01(v: Double): Double {
        if (!v.isFinite()) return 0.0
        if (v < 0.0) return 0.0
        if (v > 1.0) return 1.0
        return v
    }

    /** 墙高归一化：除以墙高基准后截断，适用条件：高度非负。 */
    fun normalizeHeight(height: Double): Double = clamp01(height / HEIGHT_BASE)

    /** 墙厚归一化：除以墙厚基准后截断，基准与墙高独立。 */
    fun normalizeThickness(thickness: Double): Double = clamp01(thickness / THICKNESS_BASE)

    /**
     * 段合法性校验。
     * 为什么 id 不能为空：排序与贡献分解都靠 id 回连原段，空 id 会让上榜结果无法溯源。
     */
    fun isValidSegment(segment: GateSegment): Boolean {
        if (segment.id.isBlank()) return false
        if (!segment.height.isFinite() || !segment.thickness.isFinite()) return false
        if (segment.height < 0.0 || segment.thickness < 0.0) return false
        return true
    }

    /**
     * 单段打分：返回总分与两侧贡献分解。
     * 为什么先归一化再加权：墙高与墙厚量纲不同，直接加权会让量级大的一侧天然占优；
     * 归一化后两侧都落在 [0,1]，权重才真正代表偏好。
     */
    fun scoreSegment(segment: GateSegment, scheme: WeightScheme): Triple<Double, Double, Double> {
        val h = normalizeHeight(segment.height)
        val t = normalizeThickness(segment.thickness)
        val heightContrib = scheme.heightWeight * h
        val thicknessContrib = scheme.thicknessWeight * t
        return Triple(heightContrib + thicknessContrib, heightContrib, thicknessContrib)
    }

    /**
     * 排序主入口。
     * 排序口径：总分降序，同分按 id 字典序升序，保证同分结果确定可复现；
     * TopK 超过样本数时取全部，小于 1 置错误码并返回空榜。
     */
    fun rank(segments: List<GateSegment>, scheme: WeightScheme, topK: Int): RankingResult {
        if (segments.isEmpty()) {
            return RankingResult(emptyList(), scheme.name, 0, ERR_EMPTY)
        }
        if (segments.any { !isValidSegment(it) }) {
            return RankingResult(emptyList(), scheme.name, 0, ERR_INVALID_SEGMENT)
        }
        if (topK < 1) {
            return RankingResult(emptyList(), scheme.name, segments.size, ERR_TOPK_INVALID)
        }
        val scored = segments.map { segment ->
            val (score, hc, tc) = scoreSegment(segment, scheme)
            SegmentScore(segment.id, score, hc, tc, 0)
        }
        val ordered = scored
            .sortedWith(compareByDescending<SegmentScore> { it.score }.thenBy { it.id })
            .mapIndexed { index, item -> item.copy(rank = index + 1) }
        val k = min(topK, ordered.size)
        return RankingResult(ordered.take(k), scheme.name, ordered.size, ERR_OK)
    }

    /** 按方案名排序：方案名解析回落逻辑收敛在 Host 内部。 */
    fun rankByName(segments: List<GateSegment>, schemeName: String, topK: Int): RankingResult =
        rank(segments, schemeByName(schemeName), topK)

    /** 墙高侧贡献占比；总分为零时平分两侧，避免除零。 */
    fun heightShare(score: SegmentScore): Double {
        if (score.score <= 0.0) return 0.5
        return score.heightContrib / score.score
    }

    /** 墙厚侧贡献占比：与高侧互补，合计为 1。 */
    fun thicknessShare(score: SegmentScore): Double = 1.0 - heightShare(score)

    /** 非法段 id 列表：供落榜标注哪些段未参与打分，空列表表示全部合法。 */
    fun invalidSegmentIds(segments: List<GateSegment>): List<String> =
        segments.filter { !isValidSegment(it) }.map { it.id }

    /** 已登记方案名列表：顺序与 SCHEMES 一致。 */
    fun schemeNames(): List<String> = SCHEMES.map { it.name }

    /** 归一化基准对：墙高基准与墙厚基准，供落榜展示打分口径。 */
    fun normalizeBases(): Pair<Double, Double> = HEIGHT_BASE to THICKNESS_BASE

    /** 两段是否同分：分差小于 1e-9 视为同分，由 id 次序决名次。 */
    fun isTied(a: SegmentScore, b: SegmentScore): Boolean =
        kotlin.math.abs(a.score - b.score) <= 1.0e-9

    /** 按 id 找得分明细；找不到返回 null，调用方自行兜底。 */
    fun findScore(scored: List<SegmentScore>, id: String): SegmentScore? =
        scored.firstOrNull { it.id == id }

    /** 取指定名次的明细；名次越界返回 null。 */
    fun scoreAtRank(result: RankingResult, rank: Int): SegmentScore? =
        result.top.firstOrNull { it.rank == rank }

    /** 方案平均权重：两权重均值，供自检权重是否偏废一侧。 */
    fun averageWeight(scheme: WeightScheme): Double =
        (scheme.heightWeight + scheme.thicknessWeight) / 2.0

    /** 方案是否均衡：两权重差小于 1e-9 视为均衡方案。 */
    fun isBalanced(scheme: WeightScheme): Boolean =
        kotlin.math.abs(scheme.heightWeight - scheme.thicknessWeight) <= 1.0e-9

    /** 方案权重偏向：高权重减厚权重，正值偏高度，负值偏厚度。 */
    fun weightBias(scheme: WeightScheme): Double = scheme.heightWeight - scheme.thicknessWeight

    /** 上榜结果内按 id 取明细；找不到返回 null。 */
    fun scoreAtId(result: RankingResult, id: String): SegmentScore? =
        result.top.firstOrNull { it.id == id }

    /** 归一化双侧取值：返回 (墙高归一值, 墙厚归一值)，供贡献分解复核。 */
    fun normalizedPair(segment: GateSegment): Pair<Double, Double> =
        normalizeHeight(segment.height) to normalizeThickness(segment.thickness)

    /** 方案权重和：两套方案均应为 1.0，供自检权重口径是否失真。 */
    fun weightSum(scheme: WeightScheme): Double = scheme.heightWeight + scheme.thicknessWeight

    /** 方案名是否已登记：未登记方案在 rankByName 中会回落，此处供调用方预检。 */
    fun isKnownScheme(name: String): Boolean = SCHEMES.any { it.name == name }

    /** TopK 截断：小于 1 回落默认值，超过样本数收敛到样本数。 */
    fun clampTopK(topK: Int, size: Int): Int {
        if (size <= 0) return 0
        val k = if (topK < 1) DEFAULT_TOP_K else topK
        return min(k, size)
    }

    /**
     * 全部段打分明细（未排名）：合法段逐一打分，rank 记 0。
     * 适用条件：Stats 层算分差与中位数时使用，不经过 TopK 截断。
     */
    fun allScored(segments: List<GateSegment>, scheme: WeightScheme): List<SegmentScore> {
        return segments.filter { isValidSegment(it) }.map { segment ->
            val (score, hc, tc) = scoreSegment(segment, scheme)
            SegmentScore(segment.id, score, hc, tc, 0)
        }
    }

    /** 得分极差：最高减最低；空序列返回 0.0。 */
    fun scoreSpread(scored: List<SegmentScore>): Double {
        if (scored.isEmpty()) return 0.0
        return scored.maxOf { it.score } - scored.minOf { it.score }
    }

    /** 得分中位数：偶数样本取中间两值均值；空序列返回 0.0。 */
    fun medianScore(scored: List<SegmentScore>): Double {
        if (scored.isEmpty()) return 0.0
        val sorted = scored.map { it.score }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /**
     * 榜首领先幅度：榜首减次席的分差；不足两段返回 0.0。
     * 为什么用绝对差而非比值：低分基线下比值会放大微小差距，绝对差更稳定。
     */
    fun topDominance(top: List<SegmentScore>): Double {
        if (top.size < 2) return 0.0
        return top[0].score - top[1].score
    }

    /** 排序结果中文注记：方案名、上榜数、榜首一行汇总。 */
    fun describeRanking(result: RankingResult): String =
        "方案 %s · 上榜 %d · 榜首 %s · 错误码 %d".format(
            result.schemeName,
            result.top.size,
            topIdOrEmpty(result),
            result.errorCode
        )

    /** 榜首 id 兜底：空榜返回空串，不在注记路径上引入 null。 */
    private fun topIdOrEmpty(result: RankingResult): String =
        result.top.firstOrNull()?.id ?: ""
}
