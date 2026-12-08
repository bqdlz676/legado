package io.legado.app.core.host.buoyancyweight

/**
 * 双权重排序汇总 Stats（buoyancyweight）。
 *
 * 对一次排序结果做队列级汇总：平均浮载比、平均与总用竹根数、榜首编号、所用方案。
 * 为什么单独汇总：排序 Host 关注逐条分差，备料与选筏要看队列整体省竹水平，两类口径分开。
 */

/** 队列汇总结果；空榜单时数值归零、榜首为空串，不抛异常。 */
data class BuoyancyWeightStats(
    val total: Int,
    val valid: Int,
    val meanBuoyRatio: Double,
    val meanPoles: Double,
    val totalPoles: Int,
    val topId: String,
    val schemeLabel: String,
) {
    companion object {
        /** 空榜单兜底。 */
        fun empty(scheme: WeightScheme): BuoyancyWeightStats =
            BuoyancyWeightStats(0, 0, 0.0, 0.0, 0, "", scheme.label)
    }
}

object BuoyancyWeightStatsHost {

    /**
     * 汇总一次排序结果。
     *
     * 口径：均值在已上榜的合法条目上取；总用竹根数为各条目根数合计；
     * 榜首取 all 列表第一条（已按总分降序）。榜单为空时各项归零。
     */
    fun summarize(result: BuoyancyWeightRankResult): BuoyancyWeightStats {
        val all = result.all
        if (all.isEmpty()) return BuoyancyWeightStats.empty(result.scheme)

        val totalPoles = all.sumOf { it.item?.poleCount ?: 0 }
        val meanRatio = all.map { it.buoyRatio }.average()
        val meanPoles = if (all.isNotEmpty()) totalPoles.toDouble() / all.size else 0.0
        val topId = all.firstOrNull()?.item?.id ?: ""

        return BuoyancyWeightStats(
            total = all.size,
            valid = all.size,
            meanBuoyRatio = meanRatio,
            meanPoles = meanPoles,
            totalPoles = totalPoles,
            topId = topId,
            schemeLabel = result.scheme.label,
        )
    }

    /** 榜首合成分占全队合成分之和的比例；全队合成分非正时返回 0.0，禁除零。 */
    fun topCompositeShare(result: BuoyancyWeightRankResult): Double {
        val all = result.all
        if (all.isEmpty()) return 0.0
        val sum = all.sumOf { it.composite }
        if (sum <= 0.0) return 0.0
        return (all.firstOrNull()?.composite ?: 0.0) / sum
    }

    /** 合成分极差（最高 − 最低）；榜单不足两条返回 0.0。 */
    fun scoreSpread(result: BuoyancyWeightRankResult): Double {
        val all = result.all
        if (all.size <= 1) return 0.0
        val max = all.maxOf { it.composite }
        val min = all.minOf { it.composite }
        return max - min
    }

    /** 全队平均合成分；空榜返回 0.0。 */
    fun meanComposite(result: BuoyancyWeightRankResult): Double =
        result.all.map { it.composite }.average()

    /**
     * 浮载比分档：低（<8）、中（8–12）、高（≥12）千克每根。
     * 档界为备料经验值，便于区分省料薄筏与高载厚筏。
     */
    fun ratioBuckets(result: BuoyancyWeightRankResult): Map<String, Int> {
        val buckets = HashMap<String, Int>()
        for (score in result.all) {
            val label = when {
                score.buoyRatio < 8.0 -> "低载比"
                score.buoyRatio < 12.0 -> "中载比"
                else -> "高载比"
            }
            buckets[label] = (buckets[label] ?: 0) + 1
        }
        return buckets
    }

    /** 榜单合法条数；即 all 列表长度。 */
    fun validCount(result: BuoyancyWeightRankResult): Int = result.all.size

    /** 榜单额定载重合计（千克）。 */
    fun totalLoad(result: BuoyancyWeightRankResult): Double =
        result.all.sumOf { it.item?.ratedLoadKg ?: 0.0 }

    /** 每条筏次平均载重（千克/条）；空榜返回 0.0，禁除零。 */
    fun meanLoadPerItem(result: BuoyancyWeightRankResult): Double {
        if (result.all.isEmpty()) return 0.0
        return totalLoad(result) / result.all.size
    }

    /** 前 n 名编号列表；n 非正时返回空表，超出榜单长度时按榜单长度取。 */
    fun topIds(result: BuoyancyWeightRankResult, n: Int): List<String> {
        if (n <= 0) return emptyList()
        return result.all.take(n).mapNotNull { it.item?.id }
    }

    /** 队列省竹水平：总载重 / 总根数（整批浮载比）；无料返回 0.0，禁除零。 */
    fun cohortRatio(result: BuoyancyWeightRankResult): Double {
        val all = result.all
        if (all.isEmpty()) return 0.0
        val totalLoad = all.sumOf { it.item?.ratedLoadKg ?: 0.0 }
        val totalPoles = all.sumOf { it.item?.poleCount ?: 0 }
        if (totalPoles <= 0) return 0.0
        return totalLoad.toDouble() / totalPoles
    }
}
