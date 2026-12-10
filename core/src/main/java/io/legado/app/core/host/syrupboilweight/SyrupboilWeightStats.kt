package io.legado.app.core.host.syrupboilweight

/**
 * 双权重排序批次汇总：队列极值、平均得分、头名批次与两段贡献合计。
 *
 * 为什么单独成层：排序名次在 Host，队列层面的画像在 Stats，
 * 两套权重方案对比也放在本层，避免 Host 承担方案对照职责。
 * 适用条件：只统计 ranks 内合法结果，被剔除批次单独计数。
 */
data class SyrupboilCohortStats(
    val schemeLabel: String,
    val maxYield: Double,
    val maxCost: Double,
    val meanScore: Double,
    val topBatchId: String,
    val topScore: Double,
    val yieldShareTotal: Double,
    val firewoodShareTotal: Double,
    val validCount: Int,
    val droppedCount: Int
) {

    companion object {
        /** 空队列兜底：极值与得分归零，头名留空串，返回对象永不 null。 */
        fun empty(scheme: SyrupboilScheme): SyrupboilCohortStats =
            SyrupboilCohortStats(
                schemeLabel = scheme.label,
                maxYield = 0.0,
                maxCost = 0.0,
                meanScore = 0.0,
                topBatchId = "",
                topScore = 0.0,
                yieldShareTotal = 0.0,
                firewoodShareTotal = 0.0,
                validCount = 0,
                droppedCount = 0
            )
    }
}

/** 两套方案对照结果：头名是否换位、头名分差、两段贡献差。 */
data class SyrupboilSchemeCompare(
    val leftScheme: String,
    val rightScheme: String,
    val topSwitched: Boolean,
    val topScoreDelta: Double,
    val topLeft: String,
    val topRight: String
)

/** 排序汇总主持。 */
object SyrupboilWeightStats {

    fun summarize(result: SyrupboilWeightResult): SyrupboilCohortStats {
        if (result.ranks.isEmpty()) return SyrupboilCohortStats.empty(result.scheme)

        val maxYield = result.ranks.maxOf { it.batch.sugarYield }
        val maxCost = result.ranks.maxOf { it.batch.firewoodCost }
        val meanScore = result.ranks.map { it.score }.average()
        val top = result.ranks.first()
        val yieldShareTotal = result.ranks.sumOf { it.yieldShare }
        val firewoodShareTotal = result.ranks.sumOf { it.firewoodShare }

        return SyrupboilCohortStats(
            schemeLabel = result.scheme.label,
            maxYield = maxYield,
            maxCost = maxCost,
            meanScore = meanScore,
            topBatchId = top.batch.batchId,
            topScore = top.score,
            yieldShareTotal = yieldShareTotal,
            firewoodShareTotal = firewoodShareTotal,
            validCount = result.ranks.size,
            droppedCount = result.droppedIds.size
        )
    }

    /**
     * 两套方案对照：同一批料分别排完后比较头名与分差。
     * 为什么记头名是否换位：换方案后排头变了，说明取舍口径真正影响排产；
     * 只看分差看不出名次翻转，两个信号都要留。
     */
    fun compareSchemes(
        left: SyrupboilWeightResult,
        right: SyrupboilWeightResult
    ): SyrupboilSchemeCompare {
        val topLeft = left.ranks.firstOrNull()?.batch?.batchId ?: ""
        val topRight = right.ranks.firstOrNull()?.batch?.batchId ?: ""
        val scoreLeft = left.ranks.firstOrNull()?.score ?: 0.0
        val scoreRight = right.ranks.firstOrNull()?.score ?: 0.0
        return SyrupboilSchemeCompare(
            leftScheme = left.scheme.label,
            rightScheme = right.scheme.label,
            topSwitched = topLeft.isNotBlank() && topRight.isNotBlank() && topLeft != topRight,
            topScoreDelta = scoreRight - scoreLeft,
            topLeft = topLeft,
            topRight = topRight
        )
    }

    /**
     * 队列出糖离散度：最高出糖与平均出糖之差。
     * 为什么看离散度：差值大说明批次间糖率悬殊，排序更有区分意义；
     * 差值小则名次主要由耗柴段拉动，台账解释名次时要留意。
     */
    fun yieldSpread(stats: SyrupboilCohortStats, result: SyrupboilWeightResult): Double {
        if (result.ranks.isEmpty()) return 0.0
        val meanYield = result.ranks.map { it.batch.sugarYield }.average()
        return stats.maxYield - meanYield
    }

    /** 队列平均出糖率：看整批料糖率水平，空队列返回零。 */
    fun meanYield(result: SyrupboilWeightResult): Double {
        if (result.ranks.isEmpty()) return 0.0
        return result.ranks.map { it.batch.sugarYield }.average()
    }

    /** 队列平均耗柴：看整批烧柴水平，空队列返回零。 */
    fun meanFirewood(result: SyrupboilWeightResult): Double {
        if (result.ranks.isEmpty()) return 0.0
        return result.ranks.map { it.batch.firewoodCost }.average()
    }

    /** 出糖段平均贡献占比：看本方案下名次主要由哪一段拉动。 */
    fun meanYieldShare(result: SyrupboilWeightResult): Double {
        if (result.ranks.isEmpty()) return 0.0
        return result.ranks.map { it.yieldShare }.average()
    }

    /** 耗柴段平均贡献占比：与出糖段占比对照，两段合计应接近一。 */
    fun meanFirewoodShare(result: SyrupboilWeightResult): Double {
        if (result.ranks.isEmpty()) return 0.0
        return result.ranks.map { it.firewoodShare }.average()
    }

    /**
     * 糖柴效率最优批次：按 sugarPerFirewood 取第一。
     * 为什么独立于双权重名次：效率榜只看柴糖换算，不受方案权重影响，
     * 两榜对照可看出省柴批次是否在双权重榜里被压低。
     */
    fun mostEfficientBatch(result: SyrupboilWeightResult): String {
        return result.ranks.maxByOrNull {
            SyrupboilWeightHost.sugarPerFirewood(it.batch)
        }?.batch?.batchId ?: ""
    }

    /** 头三名批次号：供台账抄榜；不足三名按实际条数返回。 */
    fun topBatchIds(result: SyrupboilWeightResult, limit: Int): List<String> {
        val k = if (limit <= 0) 0 else minOf(limit, result.ranks.size)
        return result.ranks.take(k).map { it.batch.batchId }
    }

    /** 方案权重注记：把两段权重落成可读句子，供榜尾说明口径。 */
    fun schemeNote(scheme: SyrupboilScheme): String {
        return "${scheme.label}方案：出糖权重 ${scheme.yieldWeight}，" +
            "耗柴权重 ${scheme.firewoodWeight}"
    }
}
