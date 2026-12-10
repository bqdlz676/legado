package io.legado.app.core.host.waterrunweight

/**
 * 双权重排序汇总（Stats 层）。
 *
 * 在排序结果上做二次统计：得分极值与中位水平、得分拉开幅度、两段贡献总量，
 * 以及份额合计是否回到 1 附近。供排程面板核对权重口径有没有跑偏。
 */

/**
 * 排序汇总结果。
 * @param validCount 参与排序条数
 * @param invalidCount 剔除坏条目数
 * @param maxScore 最高得分；无有效条为 0
 * @param minScore 最低得分；无有效条为 0
 * @param medianScore 得分中位数；偶数条取中间两值平均
 * @param scoreSpread 最高与最低得分之差，反映榜尾差距
 * @param areaContribSum 面积段加权贡献合计
 * @param hourContribSum 工时段加权贡献合计
 * @param areaShareSum 面积段份额合计，正常应接近 1
 * @param hourShareSum 工时段份额合计，正常应接近 1
 * @param headCount 头部条数（名次前三）
 * @param tailCount 尾部条数（末三位）
 * @param middleCount 中段条数（头部与尾部之外）
 * @param reportableCount 达到上报阈值的条数
 * @param headIds 头部条目标识，按名次排列
 * @param headAreaShare 头部条目面积份额合计，看大面积是否集中在头部
 */
data class WaterrunStats(
    val validCount: Int,
    val invalidCount: Int,
    val maxScore: Double,
    val minScore: Double,
    val medianScore: Double,
    val scoreSpread: Double,
    val areaContribSum: Double,
    val hourContribSum: Double,
    val areaShareSum: Double,
    val hourShareSum: Double,
    val headCount: Int,
    val tailCount: Int,
    val middleCount: Int,
    val reportableCount: Int,
    val headIds: List<String>,
    val headAreaShare: Double
) {
    /** 份额合计与 1 的偏差，用于发现总量被重复计入或漏计。 */
    fun shareDrift(): Double =
        kotlin.math.max(
            kotlin.math.abs(areaShareSum - 1.0),
            kotlin.math.abs(hourShareSum - 1.0)
        )

    /** 贡献总量中面积段占比；两段都为 0 时记 0.5 保持对称，避免除零。 */
    fun areaContribMix(): Double {
        val total = areaContribSum + hourContribSum
        if (total <= WaterrunConst.REPORT_EPSILON) return 0.5
        return areaContribSum / total
    }

    /** 中段条目占有效条比例；无有效条时为 0。 */
    fun middleRatio(): Double {
        if (validCount == 0) return 0.0
        return middleCount.toDouble() / validCount
    }

    /** 头部面积集中度：头部份额合计越高，大面积越集中在优先排程的几条上。 */
    fun headConcentration(): Double = headAreaShare

    /** 可上报条目占有效条比例；无有效条时为 0。 */
    fun reportableRatio(): Double {
        if (validCount == 0) return 0.0
        return reportableCount.toDouble() / validCount
    }

    /** 尾部条目占有效条比例；无有效条时为 0。 */
    fun tailRatio(): Double {
        if (validCount == 0) return 0.0
        return tailCount.toDouble() / validCount
    }
}

/** 汇总计算器，纯函数式。 */
class WaterrunStatsHost {

    /**
     * 从排序结果汇总。
     * 份额合计直接逐条累加；总量为 0 的批次份额全为 0，偏差记为 1，
     * 调用方可据此识别“空量批次”，而不是当成正常排程。
     */
    fun summarize(result: WaterrunRankResult): WaterrunStats {
        val scores = result.scores
        if (scores.isEmpty()) {
            return WaterrunStats(
                validCount = 0,
                invalidCount = result.invalidCount,
                maxScore = 0.0,
                minScore = 0.0,
                medianScore = 0.0,
                scoreSpread = 0.0,
                areaContribSum = 0.0,
                hourContribSum = 0.0,
                areaShareSum = 0.0,
                hourShareSum = 0.0,
                headCount = 0,
                tailCount = 0,
                middleCount = 0,
                reportableCount = 0,
                headIds = emptyList(),
                headAreaShare = 0.0
            )
        }

        val scoreList = scores.map { it.score }
        val sorted = scoreList.sorted()
        val median = medianOf(sorted)
        val n = scores.size
        // 头部取前三，尾部取末三位；不足三条时头部即全部，尾部不重复计数。
        val head = scores.filter { it.rank <= WaterrunConst.HEAD_SIZE }
        val tail = scores.filter { it.rank > n - WaterrunConst.TAIL_SIZE }
        val middle = scores - head.toSet() - tail.toSet()
        val headIds = head.map { it.id }
        val reportable = scores.count { it.reportable }
        val headAreaShare = head.sumOf { it.areaShare }

        return WaterrunStats(
            validCount = result.validCount,
            invalidCount = result.invalidCount,
            maxScore = sorted.last(),
            minScore = sorted.first(),
            medianScore = median,
            scoreSpread = sorted.last() - sorted.first(),
            areaContribSum = scores.sumOf { it.areaContrib },
            hourContribSum = scores.sumOf { it.hourContrib },
            areaShareSum = scores.sumOf { it.areaShare },
            hourShareSum = scores.sumOf { it.hourShare },
            headCount = head.size,
            tailCount = tail.size,
            middleCount = middle.size,
            reportableCount = reportable,
            headIds = headIds,
            headAreaShare = headAreaShare
        )
    }

    /** 中位数：奇数条取正中，偶数条取中间两值平均；空表由调用方兜底。 */
    private fun medianOf(sorted: List<Double>): Double {
        val n = sorted.size
        if (n == 0) return 0.0
        val mid = n / 2
        return if (n % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }
}
