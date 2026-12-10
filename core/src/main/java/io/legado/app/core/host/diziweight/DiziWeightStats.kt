package io.legado.app.core.host.diziweight

import kotlin.math.max

/**
 * 笛音排序汇总统计：把排序结果归并成候选数、极值与均值。
 * 适用条件：结果对象已由 Host 产出；这里只做归并，不重新加权。
 */
class DiziWeightStats {

    /**
     * 汇总单次排序结果。
     * 为什么极值均值只取 voices：错误分支 voices 为空，maxScore 给 0.0、meanScore 给 0.0，
     * 不拿 topK 反推全量，避免 TopK 截短后统计口径偏小。
     */
    fun summarize(result: WeightResult, candidateCount: Int): WeightStats {
        val voices = result.voices
        val maxScore = if (voices.isEmpty()) 0.0 else voices.maxOf { it.score }
        val meanScore = if (voices.isEmpty()) 0.0 else voices.map { it.score }.average()
        return WeightStats(
            candidateCount = candidateCount,
            rankedCount = voices.size,
            topKSize = result.topK.size,
            maxScore = maxScore,
            meanScore = meanScore
        )
    }

    /**
     * 贡献分解核对：返回某候选弦序与音强两套贡献占比。
     * 查不到编号返回 null 由上层处理；这里不抛异常，也不伪造一条零分记录。
     */
    fun contributionOf(result: WeightResult, index: Int): Pair<Double, Double>? {
        val voice = result.voices.firstOrNull { it.index == index } ?: return null
        return voice.orderShare to voice.loudnessShare
    }

    /** 取排序首位候选；空结果返回 null，由上层显示空态占位。 */
    fun topVoice(result: WeightResult): WeightedVoice? = result.voices.firstOrNull()

    /**
     * 两套贡献占比的总量对照：序权贡献合计与强权贡献合计。
     * 适用条件：BLENDED 方案下两者应大致互补；单方案时另一套合计为 0。
     */
    fun schemeBreakdown(result: WeightResult): Pair<Double, Double> {
        val orderTotal = result.voices.sumOf { it.orderShare }
        val loudTotal = result.voices.sumOf { it.loudnessShare }
        return orderTotal to loudTotal
    }

    /** 分数区间：最高减最低；空结果返回 0.0，不给负数区间。 */
    fun scoreRange(result: WeightResult): Double {
        if (result.voices.isEmpty()) return 0.0
        return result.voices.maxOf { it.score } - result.voices.minOf { it.score }
    }

    /** TopK 占全量的比例；空全量返回 0.0，不给除零结果。 */
    fun topKShare(result: WeightResult): Double {
        if (result.voices.isEmpty()) return 0.0
        return result.topK.size.toDouble() / result.voices.size
    }

    /** 并列候选条数；供上层判断是否需要按弦序二次排列。 */
    fun tiedCount(result: WeightResult): Int = result.voices.groupBy { it.score }.filterValues { it.size > 1 }.values.flatten().size

    /** 平均序权贡献占比；空结果返回 0.0，不拿 null 参与均值。 */
    fun meanOrderShare(result: WeightResult): Double {
        if (result.voices.isEmpty()) return 0.0
        return result.voices.map { it.orderShare }.average()
    }

    /** 两套贡献总量之差的绝对值：越大说明排序越偏向单一套权重。 */
    fun balanceGap(result: WeightResult): Double {
        val (order, loud) = schemeBreakdown(result)
        return kotlin.math.abs(order - loud)
    }

    /** 末位分数；空结果返回 0.0，不给负分占位。 */
    fun weakestScore(result: WeightResult): Double {
        return result.voices.minOfOrNull { it.score } ?: 0.0
    }

    /** 排序是否偏弦序：序权贡献合计高于强权合计；单方案时按实际分量判定。 */
    fun orderDominated(result: WeightResult): Boolean {
        val (order, loud) = schemeBreakdown(result)
        return order > loud
    }

    /** 排序是否偏音强：强权贡献合计高于序权合计；与 orderDominated 互补。 */
    fun loudnessDominated(result: WeightResult): Boolean {
        val (order, loud) = schemeBreakdown(result)
        return loud > order
    }

    /** 首位分数：供上报主音强度；空结果给 0.0 占位，不拿 null 参与上报数值累加。 */
    fun topScore(result: WeightResult): Double {
        return result.voices.maxOfOrNull { it.score } ?: 0.0
    }

    /** 已排序占候选的比例；空候选返回 0.0，不给除零结果。 */
    fun rankedRatio(result: WeightResult, candidateCount: Int): Double {
        if (candidateCount <= 0) return 0.0
        return result.voices.size.toDouble() / candidateCount
    }

    /** TopK 是否取满：topK 条数等于全量条数时为 true；空结果为 false。 */
    fun topKIsFull(result: WeightResult): Boolean {
        return result.voices.isNotEmpty() && result.topK.size == result.voices.size
    }

    /**
     * 合并两份排序统计：候选数与条数相加，极值与均值按条数重算。
     * 适用条件：两份来自同一方案；跨方案合并前先对齐加权口径，避免分值不可比。
     */
    fun merge(first: WeightStats, second: WeightStats): WeightStats {
        val ranked = first.rankedCount + second.rankedCount
        val meanScore = if (ranked == 0) 0.0 else {
            (first.meanScore * first.rankedCount + second.meanScore * second.rankedCount) / ranked
        }
        val maxScore = max(first.maxScore, second.maxScore)
        return WeightStats(
            candidateCount = first.candidateCount + second.candidateCount,
            rankedCount = ranked,
            topKSize = first.topKSize + second.topKSize,
            maxScore = maxScore,
            meanScore = meanScore
        )
    }

    /**
     * 错误码转中文短名，供上报与空态展示使用。
     * 未知码返回“其他”，不抛异常；新增错误码时先补这里的映射。
     */
    fun labelOf(code: Int): String = when (code) {
        DiziWeightHost.ERROR_OK -> "正常"
        DiziWeightHost.ERROR_EMPTY -> "空候选"
        DiziWeightHost.ERROR_ORDER_INVALID -> "弦序非正"
        DiziWeightHost.ERROR_LOUDNESS_INVALID -> "音强非法"
        DiziWeightHost.ERROR_DUPLICATE_INDEX -> "编号重复"
        else -> "其他"
    }
}
