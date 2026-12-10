package io.legado.app.core.host.birdcageform

/**
 * 形制结果汇总（birdcageform）。
 * 汇总只统计有效结果的几何量；非法结果单独按错误码计数，
 * 避免把零值混入均值而拉低形制水平。
 */

/**
 * 一批形制结果的汇总注记。
 * 空批次所有计数为零、均值为零，确定非空，不抛异常。
 */
data class BirdcageformSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val totalBars: Int,
    val avgBars: Double,
    val maxBars: Int,
    val minBars: Int,
    val totalVolume: Double,
    val avgVolume: Double,
    val maxVolume: Double,
    val minVolume: Double,
    val totalLength: Double,
    val avgBarLength: Double,
    /** 错误码 → 出现次数，便于定位哪一类形制问题最集中。 */
    val invalidByCode: Map<Int, Int>
)

/** 汇总计算器：纯函数，同一批结果多次计算结果一致（幂等）。 */
object BirdcageformStats {

    /** 对结果列表做汇总；空列表返回全零摘要，不做除零。 */
    fun summarize(results: List<BirdcageformResult>): BirdcageformSummary {
        val valid = results.filter { it.valid }
        val invalid = results.filter { !it.valid }

        val totalBars = valid.sumOf { it.barCount }
        val totalVolume = valid.sumOf { it.cavityVolume }
        val totalLength = valid.sumOf { it.barLength }
        val maxBars = valid.maxOfOrNull { it.barCount } ?: 0
        val minBars = valid.minOfOrNull { it.barCount } ?: 0
        val maxVolume = valid.maxOfOrNull { it.cavityVolume } ?: 0.0
        val minVolume = valid.minOfOrNull { it.cavityVolume } ?: 0.0

        val avgBars = if (valid.isEmpty()) 0.0 else totalBars.toDouble() / valid.size
        val avgVolume = if (valid.isEmpty()) 0.0 else totalVolume / valid.size
        val avgBarLength = if (valid.isEmpty()) 0.0 else totalLength / valid.size

        val invalidByCode = invalid.groupingBy { it.errorCode }.eachCount()

        return BirdcageformSummary(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            totalBars = totalBars,
            avgBars = avgBars,
            maxBars = maxBars,
            minBars = minBars,
            totalVolume = totalVolume,
            avgVolume = avgVolume,
            maxVolume = maxVolume,
            minVolume = minVolume,
            totalLength = totalLength,
            avgBarLength = avgBarLength,
            invalidByCode = invalidByCode
        )
    }

    /** 有效率：有效条数 / 总条数；空批次记 0，不抛除零。 */
    fun validityRate(summary: BirdcageformSummary): Double =
        if (summary.total == 0) 0.0 else summary.validCount.toDouble() / summary.total

    /** 单条平均承担的腔体积：体积 / 条数，衡量笼腔疏密；无有效结果记 0。 */
    fun volumePerBar(summary: BirdcageformSummary): Double =
        if (summary.totalBars == 0) 0.0 else summary.totalVolume / summary.totalBars

    /** 取一批结果中腔体积最大的一件；空批次返回 null 由上层兜底。 */
    fun pickLargest(results: List<BirdcageformResult>): BirdcageformResult? =
        results.filter { it.valid }.maxByOrNull { it.cavityVolume }

    /** 取腔体积最小的一件；空批次返回 null。 */
    fun pickSmallest(results: List<BirdcageformResult>): BirdcageformResult? =
        results.filter { it.valid }.minByOrNull { it.cavityVolume }

    /** 每立方厘米腔体积分摊的条数：条数 / 厘米体积；无有效结果记 0。 */
    fun barsPerCubicCm(summary: BirdcageformSummary): Double {
        val cm3 = summary.totalVolume / MM3_PER_CM3
        return if (cm3 <= 0.0) 0.0 else summary.totalBars / cm3
    }

    /** 有效结果条数占比：有效 / 总数；空批次记 0。 */
    fun validRatio(summary: BirdcageformSummary): Double =
        if (summary.total == 0) 0.0 else summary.validCount.toDouble() / summary.total

    /** 只取有效结果，供后续工序单独成批。 */
    fun validOnly(results: List<BirdcageformResult>): List<BirdcageformResult> =
        results.filter { it.valid }

    /** 体积跨度：最大体积减最小体积，看一批笼品大小是否齐整。 */
    fun volumeSpread(summary: BirdcageformSummary): Double =
        summary.maxVolume - summary.minVolume

    /** 单条平均用料长度：总条长 / 总条数；无条数记 0。 */
    fun lengthPerBar(summary: BirdcageformSummary): Double =
        if (summary.totalBars == 0) 0.0 else summary.totalLength / summary.totalBars
}
