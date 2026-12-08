package io.legado.app.core.host.jadeweight

/**
 * jadeweight 评级汇总宿主：对已排条目算均分、最高最低分并记录方案。
 * 适用条件：输入为 JadeweightHost 产出的 WeightResult；错误态空榜按零分口径汇总。
 * 聚合口径：分解标志恒为真，份额明细保留在条目内，汇总层只取合计分。
 */
class JadeweightStats {

    /** 汇总入口：一趟遍历取合计分的累加、极值，空榜各项记零。 */
    fun summarize(result: WeightResult): WeightStats {
        val ranked = result.ranked
        if (ranked.isEmpty()) {
            return WeightStats(
                itemCount = 0,
                avgScore = 0.0,
                maxScore = 0.0,
                minScore = 0.0,
                scheme = result.scheme,
                decomposed = true
            )
        }
        var sum = 0.0
        var max = Double.NEGATIVE_INFINITY
        var min = Double.POSITIVE_INFINITY
        for (entry in ranked) {
            val total = entry.contribution.total
            sum += total
            if (total > max) {
                max = total
            }
            if (total < min) {
                min = total
            }
        }
        return WeightStats(
            itemCount = ranked.size,
            avgScore = sum / ranked.size,
            maxScore = max,
            minScore = min,
            scheme = result.scheme,
            decomposed = true
        )
    }

    /** TopK 均分：供图谱只看榜首梯队，空榜返回零而不是除零。 */
    fun topKAverage(result: WeightResult): Double {
        if (result.topK.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (entry in result.topK) {
            sum += entry.contribution.total
        }
        return sum / result.topK.size
    }

    /** 榜首条目：空榜返回 null 由调用方判空；这是汇总层唯一允许缺值的出口。 */
    fun firstPlace(result: WeightResult): WeightRanked? {
        return result.topK.firstOrNull()
    }

    /** 方案对照：同一批器物在两套权重下的榜首 id，供评级口径复核。 */
    fun schemeLabel(scheme: WeightScheme): String {
        return scheme.label
    }

    /** 贡献结构汇总：全榜铭文份额均值，判断整批器物以铭文还是纹饰见长。 */
    fun averageCharShare(result: WeightResult): Double {
        if (result.ranked.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (entry in result.ranked) {
            sum += entry.contribution.charShare
        }
        return sum / result.ranked.size
    }

    /** 方案名称清单：导出两套可切方案标签，供切换控件枚举展示。 */
    fun schemeLabels(): List<String> {
        return WeightScheme.values().map { it.label }
    }

    /** 分档计数：按名次分档统计条目数，供图谱梯队概览使用。 */
    fun bandCounts(result: WeightResult): Map<RankBand, Int> {
        val counts = mutableMapOf<RankBand, Int>()
        val total = result.ranked.size
        val host = JadeweightHost()
        for (entry in result.ranked) {
            val band = host.rankBand(entry, total)
            counts[band] = (counts[band] ?: 0) + 1
        }
        return counts
    }

    /** 榜首与末流分差：衡量榜单拉开程度，空榜返回零。 */
    fun scoreSpread(result: WeightResult): Double {
        if (result.ranked.isEmpty()) {
            return 0.0
        }
        return result.statsMax() - result.statsMin()
    }

    /** 内部取最高分：汇总层复用，避免重复遍历极值。 */
    private fun WeightResult.statsMax(): Double {
        return this.ranked.maxByOrNull { it.contribution.total }?.contribution?.total ?: 0.0
    }

    /** 内部取最低分：汇总层复用，空榜记零。 */
    private fun WeightResult.statsMin(): Double {
        return this.ranked.minByOrNull { it.contribution.total }?.contribution?.total ?: 0.0
    }
}
