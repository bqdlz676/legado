package io.legado.app.core.host.drawpullweight

/**
 * 排序批次统计：综合分均值、两线贡献占比均值、通畅度/工时均值、拒收计数、方案对照摘要。
 */
data class WeightStats(
    val total: Int,
    val ranked: Int,
    val rejected: Int,
    val averageComposite: Double,
    val averageOpennessScore: Double,
    val averageLaborMin: Double,
    val averageOpennessShare: Double,
    val averageLaborShare: Double,
    val topIds: List<String>,
)

class DrawPullWeightStats {

    /** 汇总排序结果；空表回退全零确定对象。 */
    fun summarize(result: WeightResult, topN: Int): WeightStats {
        val entries = result.entries
        // 均值除零保护：空表回退 0.0，避免 0/0 产生 NaN。
        val averageComposite = if (entries.isEmpty()) 0.0 else entries.sumOf { it.composite } / entries.size
        val averageOpen = if (entries.isEmpty()) 0.0 else entries.sumOf { it.opennessScore } / entries.size
        val averageLabor = if (entries.isEmpty()) 0.0 else entries.sumOf { it.laborMin } / entries.size
        val averageOpenShare = if (entries.isEmpty()) 0.0 else entries.sumOf { it.opennessShare } / entries.size
        val averageLaborShare = if (entries.isEmpty()) 0.0 else entries.sumOf { it.laborShare } / entries.size
        val safeN = if (topN <= 0) 0 else topN
        val topIds = entries.take(safeN).map { it.id }
        return WeightStats(
            total = entries.size + result.rejected.size,
            ranked = entries.size,
            rejected = result.rejected.size,
            averageComposite = averageComposite,
            averageOpennessScore = averageOpen,
            averageLaborMin = averageLabor,
            averageOpennessShare = averageOpenShare,
            averageLaborShare = averageLaborShare,
            topIds = topIds,
        )
    }

    /** 两线贡献占比之和：正常应趋近 1.0；用于自检分解口径是否闭合。 */
    fun shareClosure(entry: WeightEntry): Double {
        return entry.opennessShare + entry.laborShare
    }

    /** 方案对照：两套方案 Top1 编号是否一致；不一致说明权重倾向改变了首位排序。 */
    fun top1Flip(balanced: WeightResult, opennessFirst: WeightResult): Boolean {
        val a = balanced.entries.firstOrNull()?.id
        val b = opennessFirst.entries.firstOrNull()?.id
        return a != b
    }

    /** 拒收原因计数：按原因码聚合，码值分布直接反映主要拒收类型，供录入侧针对性提示。 */
    fun rejectedReasonTally(result: WeightResult): Map<Int, Int> {
        return result.rejected.groupingBy { it.reasonCode }.eachCount()
    }

    /** 拒收率：拒收条目占整批比例；空批回退 0.0。 */
    fun rejectedRatio(stats: WeightStats): Double {
        if (stats.total == 0) return 0.0
        return stats.rejected.toDouble() / stats.total
    }

    /** 批次综合分跨度：最高减最低；空表或单件回退 0.0。 */
    fun compositeSpread(result: WeightResult): Double {
        if (result.entries.size <= 1) return 0.0
        val max = result.entries.maxOf { it.composite }
        val min = result.entries.minOf { it.composite }
        return max - min
    }

    /** 综合分最高条目编号：空表回退空串，避免调用方取到 null。 */
    fun topEntryId(result: WeightResult): String {
        return result.entries.firstOrNull()?.id ?: ""
    }

    /** 两方案名次翻转条目数：名次差大于 0 的编号计数，衡量方案敏感性。 */
    fun flippedCount(delta: Map<String, Int>): Int {
        return delta.count { it.value > 0 }
    }

    /** 拒收条目编号列表：按原顺序保留，界面列示问题条目时不必再回原始批次重排。 */
    fun rejectedIds(result: WeightResult): List<String> {
        return result.rejected.map { it.item.id }
    }

    /** 通畅线平均原始贡献：衡量通畅度在综合分里的绝对分量；空表回退 0.0。 */
    fun averageOpennessContribution(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.opennessContribution } / result.entries.size
    }

    /** 工时分段计数：短/常/长工条目数，按条目原始工时归类，供批次结构对照。 */
    fun laborBandTally(result: WeightResult): Map<Int, Int> {
        return result.entries.groupingBy { laborBand(it.laborMin) }.eachCount()
    }

    /** 工时线平均归一化分：衡量工时维度的整体优劣；空表回退 0.0。 */
    fun averageLaborScore(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.laborScore } / result.entries.size
    }
}
