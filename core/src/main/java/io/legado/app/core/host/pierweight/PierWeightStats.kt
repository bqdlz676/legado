package io.legado.app.core.host.pierweight

/**
 * 排序批次汇总：核对贡献分解是否闭合，判断本批由哪一侧主导。
 *
 * 为什么单独做分解核对：排序分由两段加权合成，统计层再把两段加总，
 * 可以发现归一化或权重换算有没有漏项；两段之和应等于总分之和。
 */
data class PierWeightStatsSummary(
    val total: Int,
    val meanScore: Double,
    val minScore: Double,
    val maxScore: Double,
    val spanPartTotal: Double,
    val loadPartTotal: Double,
    val averageSpanShare: Double,
    /** dominant = "span" / "load" / "tie"，按两段总量比较。 */
    val dominant: String,
    val topIds: List<String>,
    val spanLeaderId: String,
    val loadLeaderId: String,
    val aboveMeanCount: Int,
    val topTieCount: Int
)

object PierWeightStats {

    /** Top 列表跨径分量合计；空表回退 0.0。 */
    fun spanPartTotal(scores: List<PierWeightScore>): Double =
        scores.sumOf { it.spanPart }

    /** Top 列表荷载分量合计；空表回退 0.0。 */
    fun loadPartTotal(scores: List<PierWeightScore>): Double =
        scores.sumOf { it.loadPart }

    /** 总分合计；用于和两段分量合计做闭合核对。 */
    fun totalScore(scores: List<PierWeightScore>): Double =
        scores.sumOf { it.score }

    /** 平均总分；空表回退 0.0。 */
    fun meanScore(scores: List<PierWeightScore>): Double =
        if (scores.isEmpty()) 0.0 else scores.map { it.score }.average()

    /** 最低总分；空表回退 0.0。 */
    fun minScore(scores: List<PierWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.map { it.score }.minOrNull() ?: 0.0
    }

    /** 最高总分；空表回退 0.0。 */
    fun maxScore(scores: List<PierWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.map { it.score }.maxOrNull() ?: 0.0
    }

    /** 总分区间；空表回退 (0.0, 0.0)。 */
    fun scoreRange(scores: List<PierWeightScore>): Pair<Double, Double> =
        minScore(scores) to maxScore(scores)

    /** 前 n 名编号列表；n 不大于 0 返回空表，超出条数按实际条数返回。 */
    fun topIds(scores: List<PierWeightScore>, n: Int): List<String> {
        if (n <= 0) return emptyList()
        return scores.sortedBy { it.rank }.take(n).map { it.id }
    }

    /** 高于给定阈值的条数；阈值为分量纲分数，由调用方按方案口径传入。 */
    fun countAbove(scores: List<PierWeightScore>, threshold: Double): Int =
        scores.count { it.score >= threshold }

    /** 平均跨径占比：反映本批名次主要由哪一类指标撑起。 */
    fun averageSpanShare(scores: List<PierWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.map { it.spanShare() }.average()
    }

    /**
     * 主导侧判定：比较两段总量，差值在 1e-9 内视为持平。
     * 小容差用于吸收浮点累加误差，避免尾差把同一方案误判成交替主导。
     */
    fun dominantSide(scores: List<PierWeightScore>): String {
        val span = spanPartTotal(scores)
        val load = loadPartTotal(scores)
        if (kotlin.math.abs(span - load) <= 1e-9) return "tie"
        return if (span > load) "span" else "load"
    }

    /** 原始得分清单：按原名次顺序返回，供外部做自定义排序或导出。 */
    fun scoreList(scores: List<PierWeightScore>): List<Double> =
        scores.map { it.score }

    /** 批次是否为空；空批次不产出任何分量合计。 */
    fun isEmptyBatch(scores: List<PierWeightScore>): Boolean = scores.isEmpty()

    /** 按编号查取得分；查无此编号回退 null，由调用方决定缺省展示。 */
    fun findById(scores: List<PierWeightScore>, id: String): PierWeightScore? =
        scores.firstOrNull { it.id == id }

    /** 平均跨径分量；空表回退 0.0。 */
    fun averageSpanPart(scores: List<PierWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.map { it.spanPart }.average()
    }

    /** 平均荷载分量；空表回退 0.0。 */
    fun averageLoadPart(scores: List<PierWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.map { it.loadPart }.average()
    }

    /** 跨径分量最高的条目编号；空表回退空串。 */
    fun spanLeaderId(scores: List<PierWeightScore>): String {
        if (scores.isEmpty()) return ""
        return scores.maxByOrNull { it.spanPart }?.id ?: ""
    }

    /** 荷载分量最高的条目编号；空表回退空串。 */
    fun loadLeaderId(scores: List<PierWeightScore>): String {
        if (scores.isEmpty()) return ""
        return scores.maxByOrNull { it.loadPart }?.id ?: ""
    }

    /** 均分以上的条目条数；用于判断名次是否集中在头部。 */
    fun aboveMeanCount(scores: List<PierWeightScore>): Int {
        val mean = meanScore(scores)
        return scores.count { it.score >= mean }
    }

    /** 达到给定分数以上的条目列表；按原名次顺序返回。 */
    fun scoresAtOrAbove(scores: List<PierWeightScore>, threshold: Double): List<PierWeightScore> =
        scores.filter { it.score >= threshold }

    /** 与最高分并列的条目数；用于识别榜首是否同分。 */
    fun topTieCount(scores: List<PierWeightScore>): Int {
        if (scores.isEmpty()) return 0
        val top = scores.maxByOrNull { it.score }?.score ?: 0.0
        return scores.count { kotlin.math.abs(it.score - top) <= 1e-9 }
    }

    /** 一次性汇总：条数、均分与区间、两段合计、平均占比、主导侧与前列编号。 */
    fun summarize(scores: List<PierWeightScore>): PierWeightStatsSummary {
        val span = spanPartTotal(scores)
        val load = loadPartTotal(scores)
        return PierWeightStatsSummary(
            total = scores.size,
            meanScore = meanScore(scores),
            minScore = minScore(scores),
            maxScore = maxScore(scores),
            spanPartTotal = span,
            loadPartTotal = load,
            averageSpanShare = averageSpanShare(scores),
            dominant = dominantSide(scores),
            topIds = topIds(scores, scores.size),
            spanLeaderId = spanLeaderId(scores),
            loadLeaderId = loadLeaderId(scores),
            aboveMeanCount = aboveMeanCount(scores),
            topTieCount = topTieCount(scores)
        )
    }
}
