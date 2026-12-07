package io.legado.app.core.host.lacinghookweight

/**
 * 排序汇总层：对一次排序结果做条目级统计、主导归类，并支持两套方案 TopK 交集比对。
 * 空结果返回零值汇总，不抛异常。
 */
data class WeightSummary(
    val totalCount: Int,
    val schemeCode: String,
    val schemeLabel: String,
    val bestId: String,
    val worstId: String,
    val avgPatternShare: Double,
    val avgTimeShare: Double,
    val avgScore: Double,
    val minScore: Double,
    val maxScore: Double,
    val patternLedCount: Int,
    val timeLedCount: Int,
    val balancedCount: Int,
    val tieCount: Int,
    val topKSize: Int
)

/** 排序统计宿主：均值在空集合上回退 0.0，极值条目在空列表上回退空标识。 */
class LacinghookWeightStats {

    /**
     * 汇总单次排序结果。
     * 为什么分别记两段占比均值：可判断整批花板是靠花型得分还是靠省时得分，
     * 为切换权重方案提供量化依据；主导归类把每条条目划入三类，便于看名单结构。
     */
    fun summarize(result: WeightResult): WeightSummary {
        val entries = result.entries
        if (entries.isEmpty()) {
            return WeightSummary(0, result.schemeCode, result.schemeLabel, "", "",
                0.0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0, 0, 0)
        }
        val avgPattern = entries.sumOf { it.patternShare } / entries.size
        val avgTime = entries.sumOf { it.timeShare } / entries.size
        val avgScore = entries.sumOf { it.score } / entries.size
        val minScore = entries.minOfOrNull { it.score } ?: 0.0
        val maxScore = entries.maxOfOrNull { it.score } ?: 0.0
        val patternLed = entries.count { dominance(it) == ShareDominance.PATTERN_LED }
        val timeLed = entries.count { dominance(it) == ShareDominance.TIME_LED }
        val balanced = entries.count { dominance(it) == ShareDominance.BALANCED }
        val tieCount = countTies(entries)
        val best = entries.firstOrNull()?.id ?: ""
        val worst = entries.lastOrNull()?.id ?: ""
        return WeightSummary(
            totalCount = entries.size,
            schemeCode = result.schemeCode,
            schemeLabel = result.schemeLabel,
            bestId = best,
            worstId = worst,
            avgPatternShare = avgPattern,
            avgTimeShare = avgTime,
            avgScore = avgScore,
            minScore = minScore,
            maxScore = maxScore,
            patternLedCount = patternLed,
            timeLedCount = timeLed,
            balancedCount = balanced,
            tieCount = tieCount,
            topKSize = result.topK.size
        )
    }

    /**
     * 判断单条条目由哪一段主导。
     * 占比差在容差内记两段均衡；纹样占比更高记纹样主导，否则记耗时主导。
     * 容差口径与模型层 ShareDominance 保持一致，避免两处各划各的界。
     */
    private fun dominance(entry: RankedEntry): String {
        val diff = entry.patternShare - entry.timeShare
        return when {
            diff > ShareDominance.TOLERANCE -> ShareDominance.PATTERN_LED
            diff < -ShareDominance.TOLERANCE -> ShareDominance.TIME_LED
            else -> ShareDominance.BALANCED
        }
    }

    /**
     * 统计同分相邻对数。
     * 为什么数同分：同分越多说明权重区分度越弱，选型时需要靠标识次序兜底；
     * 只数相邻相等对，不重复计数，保证同一份名单结果稳定。
     */
    private fun countTies(entries: List<RankedEntry>): Int {
        var ties = 0
        for (index in 1 until entries.size) {
            if (entries[index].score == entries[index - 1].score) {
                ties += 1
            }
        }
        return ties
    }

    /**
     * 两段占比平均差距：越大说明得分来源越集中在某一段，越小说明越靠两段均衡支撑。
     * 空结果记 0.0，避免除零。
     */
    fun averageShareGap(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        val gap = result.entries.sumOf { kotlin.math.abs(it.patternShare - it.timeShare) }
        return gap / result.entries.size
    }

    /** 比较两份汇总的平均得分，返回得分更高的方案代码；持平返回先传入的方案。 */
    fun strongerScheme(first: WeightSummary, second: WeightSummary): String {
        return if (second.avgScore > first.avgScore) second.schemeCode else first.schemeCode
    }

    /** 按名次取标识列表，名次即列表顺序；空结果返回空列表。 */
    fun rankedIds(result: WeightResult): List<String> {
        return result.entries.map { it.id }
    }

    /** 纹样主导条目标识列表：纹样占比显著高于耗时占比的条目，供花型优先名单复核。 */
    fun patternLedIds(result: WeightResult): List<String> {
        return result.entries.filter { dominance(it) == ShareDominance.PATTERN_LED }.map { it.id }
    }

    /** 耗时主导条目标识列表：耗时占比显著高于纹样占比的条目，供省时名单复核。 */
    fun timeLedIds(result: WeightResult): List<String> {
        return result.entries.filter { dominance(it) == ShareDominance.TIME_LED }.map { it.id }
    }

    /** 两段均衡条目标识列表：占比差在容差内，得分不偏科。 */
    fun balancedIds(result: WeightResult): List<String> {
        return result.entries.filter { dominance(it) == ShareDominance.BALANCED }.map { it.id }
    }

    /** 得分跨度：最高分减最低分，空结果记 0.0，反映名单区分度强弱。 */
    fun scoreSpread(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return (result.entries.maxOfOrNull { it.score } ?: 0.0) -
            (result.entries.minOfOrNull { it.score } ?: 0.0)
    }

    /** 方案标签回读：结果内留存方案中文名，供报表标题直接展示。 */
    fun schemeLabelOf(result: WeightResult): String {
        return result.schemeLabel
    }

    /** 复核 TopK 截取条数：与结果内 topK 尺寸同源，供名单页直接读取。 */
    fun topKSizeOf(result: WeightResult): Int {
        return result.topK.size
    }

    /** 方案代码回读：供两套方案结果做集合比对时标识口径。 */
    fun schemeCodeOf(result: WeightResult): String {
        return result.schemeCode
    }

    /**
     * 计算两套方案 TopK 的交集条数。
     * 为什么按标识集合比对：排名口径可能因权重不同而错位，集合交集只看入选不看名次，
     * 用于评估方案切换对首选名单的扰动大小。
     */
    fun topKOverlap(first: WeightResult, second: WeightResult): Int {
        val left = first.topK.map { it.id }.toSet()
        val right = second.topK.map { it.id }.toSet()
        return left.intersect(right).size
    }
}
