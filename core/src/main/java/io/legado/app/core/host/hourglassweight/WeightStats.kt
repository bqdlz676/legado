package io.legado.app.core.host.hourglassweight

/**
 * 双权重统计：对排序结论做均分、中位分、榜首份额、TopK 份额与差距汇总。
 * 空结论产出零值报表；所有比值在分母为 0 时记 0，禁止除零。
 */

/** 排序派生报表；份额类字段均为 0..1 的比例。 */
data class WeightStatReport(
    /** 参与排序的有效条目数。 */
    val count: Int,

    /** 总分算术平均。 */
    val meanComposite: Double,

    /** 总分中位数；偶数条取中间两值平均。 */
    val medianComposite: Double,

    /** 榜首标识；空表记空串。 */
    val topEntryId: String,

    /** 榜首总分占全体总分之比。 */
    val topShare: Double,

    /** TopK 总分占全体总分之比。 */
    val topKShare: Double,

    /** 榜首与次名的总分差；只有一条时记 0。 */
    val leaderGap: Double,

    /** 总分极差：最高减最低。 */
    val scoreRange: Double,

    /** 全体精度段平均占比。 */
    val meanPrecisionShare: Double,

    /** 全体时长段平均占比。 */
    val meanDurationShare: Double,

    /** 有效条目占全部输入的比例 0..1；用于判断剔除是否过重。 */
    val validityRate: Double,

    /** TopK 容量占有效条目比例 0..1；等于 1 表示取回了全量排序。 */
    val topKCapacity: Double,

    /** 两段平均占比之差的绝对值：越小说明两段贡献越均衡。 */
    val balanceDelta: Double
)

class WeightStats {

    /**
     * 生成排序派生报表。
     * 适用条件：conclusion 来自 WeightHost.evaluate；本函数不重新打分。
     */
    fun analyze(conclusion: WeightConclusion): WeightStatReport {
        val entries = conclusion.entries
        if (entries.isEmpty()) {
            return WeightStatReport(
                count = 0,
                meanComposite = 0.0,
                medianComposite = 0.0,
                topEntryId = "",
                topShare = 0.0,
                topKShare = 0.0,
                leaderGap = 0.0,
                scoreRange = 0.0,
                meanPrecisionShare = 0.0,
                meanDurationShare = 0.0,
                validityRate = 0.0,
                topKCapacity = 0.0,
                balanceDelta = 0.0
            )
        }

        val composites = entries.map { it.composite }
        val total = composites.sum()
        val mean = if (entries.isEmpty()) 0.0 else composites.average()
        val median = medianOf(composites)

        val top = entries.first()
        val topShare = safeRatio(top.composite, total)
        val topKTotal = conclusion.topK.sumOf { it.composite }
        val topKShare = safeRatio(topKTotal, total)

        // 领先差距：次名存在时取榜首减次名；单条记 0。
        val leaderGap = if (entries.size >= 2) entries[0].composite - entries[1].composite else 0.0
        val maxComp = composites.maxOrNull() ?: 0.0
        val minComp = composites.minOrNull() ?: 0.0
        val range = maxComp - minComp

        val meanPShare = entries.map { it.precisionShare }.average()
        val meanDShare = entries.map { it.durationShare }.average()

        // 有效率：有效条目 /（有效 + 剔除）；输入为空时上层已回退零报表。
        val totalInput = entries.size + conclusion.dropped.size
        val validityRate = if (totalInput > 0) entries.size.toDouble() / totalInput.toDouble() else 0.0
        // TopK 容量占比：取回条数 / 有效条数；有效表非空才计算。
        val topKCapacity = if (entries.isNotEmpty()) {
            conclusion.topK.size.toDouble() / entries.size.toDouble()
        } else {
            0.0
        }
        // 均衡差：两段平均占比之差取绝对值，反映本组排序更偏哪一段。
        val balanceDelta = kotlin.math.abs(meanPShare - meanDShare)

        return WeightStatReport(
            count = entries.size,
            meanComposite = mean,
            medianComposite = median,
            topEntryId = top.id,
            topShare = topShare,
            topKShare = topKShare,
            leaderGap = leaderGap,
            scoreRange = range,
            meanPrecisionShare = meanPShare,
            meanDurationShare = meanDShare,
            validityRate = validityRate,
            topKCapacity = topKCapacity,
            balanceDelta = balanceDelta
        )
    }

    /** 中位数：先排序再按条数取中位；空表回退 0。 */
    private fun medianOf(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 安全比值：分母不大于 0 记 0；分子非有限记 0。 */
    private fun safeRatio(numerator: Double, denominator: Double): Double = when {
        !numerator.isFinite() -> 0.0
        !denominator.isFinite() || denominator <= 0.0 -> 0.0
        else -> numerator / denominator
    }
}
