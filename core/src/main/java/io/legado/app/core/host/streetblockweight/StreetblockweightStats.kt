package io.legado.app.core.host.streetblockweight

/**
 * 排序结果批量汇总与方案对照。
 *
 * 汇总只统计成功排序表；失败结果单独计数。两套方案的 TopK 重叠度
 * 用来判断排序结论对权重选择是否敏感：重叠低说明换口径会改排名，展示时须注明方案。
 */
data class WeightSummary(
    /** 输入条目数。 */
    val count: Int,
    /** 成功排序条目数。 */
    val okCount: Int,
    /** 失败条目数。 */
    val failCount: Int,
    /** 成功样本平均分。 */
    val avgTotal: Double,
    /** 第一名标识，无成功样本时为 null。 */
    val topId: String?,
    /** 第一名总分。 */
    val topTotal: Double,
    /** 第二名总分，不足两名时为 0。 */
    val secondTotal: Double,
    /** 第一名对第二名的领先分差，不足两名时为 0。 */
    val topGap: Double
)

/** 两套方案 TopK 对照结果。 */
data class OverlapResult(
    /** 两边都进入榜单的街区标识（按字母序排列，便于对照）。 */
    val common: List<String>,
    /** 重叠比例：共同条数 / 两边榜单较短者长度；任一边为空时为 0。 */
    val ratio: Double
)

/** 汇总计算器：纯函数。 */
object StreetblockweightStats {

    /** 空批占位。 */
    val EMPTY = WeightSummary(
        count = 0,
        okCount = 0,
        failCount = 0,
        avgTotal = 0.0,
        topId = null,
        topTotal = 0.0,
        secondTotal = 0.0,
        topGap = 0.0
    )

    /** 汇总单次排序结果：平均分取成功样本，头两名从榜单首位取。 */
    fun summarize(outcome: WeightOutcome): WeightSummary {
        return when (outcome) {
            is WeightOutcome.Ok -> {
                val scores = outcome.scores
                if (scores.isEmpty()) {
                    return EMPTY
                }
                val avg = scores.sumOf { it.total } / scores.size
                val top = scores.first()
                val second = scores.getOrNull(1)
                WeightSummary(
                    count = scores.size,
                    okCount = scores.size,
                    failCount = 0,
                    avgTotal = avg,
                    topId = top.id,
                    topTotal = top.total,
                    secondTotal = second?.total ?: 0.0,
                    topGap = top.total - (second?.total ?: top.total)
                )
            }
            is WeightOutcome.Fail -> EMPTY.copy(failCount = 1)
        }
    }

    /**
     * 两套方案榜单重叠度。
     * 分母取较短榜单：单边榜单过长时，用较长者做分母会稀释重叠信号；
     * 较短者代表“两边都覆盖到的最大可比范围”。
     */
    fun overlap(a: WeightOutcome, b: WeightOutcome): OverlapResult {
        val idsA = idsOf(a)
        val idsB = idsOf(b)
        if (idsA.isEmpty() || idsB.isEmpty()) {
            return OverlapResult(emptyList(), 0.0)
        }
        val common = idsA.intersect(idsB).sorted()
        val denominator = minOf(idsA.size, idsB.size)
        val ratio = if (denominator == 0) 0.0 else common.size.toDouble() / denominator
        return OverlapResult(common, ratio)
    }

    /** 取榜单标识集；失败结果视为空榜。 */
    private fun idsOf(outcome: WeightOutcome): Set<String> =
        when (outcome) {
            is WeightOutcome.Ok -> outcome.scores.map { it.id }.toSet()
            is WeightOutcome.Fail -> emptySet()
        }

    /** 分差是否显著：领先超过全批平均分的两成视为拉开档次，阈值口径写在这里。 */
    fun gapIsNoticeable(summary: WeightSummary): Boolean =
        summary.okCount >= 2 && summary.topGap >= summary.avgTotal * 0.2

    /**
     * 得分区间：最低/最高分与总体方差。
     * 方差小说明批次街区体量接近，排名对权重微调敏感；方差大说明层级分明。
     */
    fun interval(outcome: WeightOutcome): ScoreInterval {
        val scores = when (outcome) {
            is WeightOutcome.Ok -> outcome.scores
            is WeightOutcome.Fail -> emptyList()
        }
        if (scores.isEmpty()) {
            return ScoreInterval(0.0, 0.0, 0.0, 0)
        }
        val avg = scores.sumOf { it.total } / scores.size
        val variance = scores.sumOf { (it.total - avg) * (it.total - avg) } / scores.size
        return ScoreInterval(
            min = scores.minOf { it.total },
            max = scores.maxOf { it.total },
            variance = variance,
            count = scores.size
        )
    }

    /** 头部街区标识清单：按榜单名次取前 size 条；size 小于等于 0 返回空。 */
    fun headBlocks(outcome: WeightOutcome, size: Int): List<String> {
        val scores = when (outcome) {
            is WeightOutcome.Ok -> outcome.scores
            is WeightOutcome.Fail -> emptyList()
        }
        if (size <= 0) {
            return emptyList()
        }
        return scores.take(size).map { it.id }
    }

    /**
     * 方案灵敏度：1 减两套方案 TopK 重叠比例。
     * 灵敏度越高，换权重方案越会改动推荐名单，展示时必须注明当前方案。
     */
    fun sensitivity(overlap: OverlapResult): Double =
        1.0 - overlap.ratio

    /** 得分极差：最高分减最低分；空榜或失败结果返回 0。 */
    fun scoreSpread(outcome: WeightOutcome): Double {
        val interval = interval(outcome)
        return interval.max - interval.min
    }

    /** 榜单是否存在并列：分组后任一组多于一条即视为有并列。 */
    fun hasTies(outcome: WeightOutcome): Boolean {
        val scores = when (outcome) {
            is WeightOutcome.Ok -> outcome.scores
            is WeightOutcome.Fail -> emptyList()
        }
        val groups = StreetblockweightHost.groupedTies(scores)
        return groups.any { it.value.size > 1 }
    }
}
