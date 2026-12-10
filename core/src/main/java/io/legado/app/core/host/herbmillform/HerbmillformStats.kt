package io.legado.app.core.host.herbmillform

/** 批次形制汇总：只统计 success=true 的结果，失败批次计入 invalidCount 并按错误码分桶。 */
class HerbmillformStats {

    /** 汇总摘要：均值在空批次时回落为 0，避免调用方拿到 NaN。 */
    data class HerbmillformSummary(
        val totalCount: Int,
        val validCount: Int,
        val invalidCount: Int,
        val averageFeedKg: Double,
        val averageGrindAreaCm2: Double,
        val averageYieldRate: Double,
        val minYieldRate: Double,
        val maxYieldRate: Double,
        val yieldSpread: Double,
        val invalidByCode: Map<HerbmillformErrorCode, Int>
    )

    /** 汇总入口：空列表回全零摘要，计数与均值均做除零保护，不抛异常。 */
    fun summarize(results: List<HerbmillformResult>): HerbmillformSummary {
        val valid = results.filter { it.success }
        val invalid = results.filter { !it.success }
        // 错误码分桶：所有枚举都建键，缺项记 0，便于注记表固定列展示。
        val invalidByCode = HerbmillformErrorCode.values().associateWith { code ->
            invalid.count { it.errorCode == code }
        }
        if (valid.isEmpty()) {
            return HerbmillformSummary(
                totalCount = results.size,
                validCount = 0,
                invalidCount = invalid.size,
                averageFeedKg = 0.0,
                averageGrindAreaCm2 = 0.0,
                averageYieldRate = 0.0,
                minYieldRate = 0.0,
                maxYieldRate = 0.0,
                yieldSpread = 0.0,
                invalidByCode = invalidByCode
            )
        }
        val feedSum = valid.sumOf { it.feedKg }
        val areaSum = valid.sumOf { it.grindAreaCm2 }
        val yieldSum = valid.sumOf { it.yieldRate }
        val yieldValues = valid.map { it.yieldRate }
        val minYield = yieldValues.minOrNull() ?: 0.0
        val maxYield = yieldValues.maxOrNull() ?: 0.0
        return HerbmillformSummary(
            totalCount = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            averageFeedKg = feedSum / valid.size,
            averageGrindAreaCm2 = areaSum / valid.size,
            averageYieldRate = yieldSum / valid.size,
            minYieldRate = minYield,
            maxYieldRate = maxYield,
            yieldSpread = maxYield - minYield,
            invalidByCode = invalidByCode
        )
    }

    /** 合格率视角：有效批次占比，空列表记 0，供工艺台账横向比较。 */
    fun validRate(results: List<HerbmillformResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.success }.toDouble() / results.size
    }

    /**
     * 出粉率中位数：有效批次按比率排序取中位；偶数批次取中间两档均值。
     * 中位数比均值更抗极端形制拉偏，用于判断整批台账的常规水位。
     */
    fun medianYield(results: List<HerbmillformResult>): Double {
        val valid = results.filter { it.success }.map { it.yieldRate }.sorted()
        if (valid.isEmpty()) return 0.0
        val middle = valid.size / 2
        return if (valid.size % 2 == 1) valid[middle] else (valid[middle - 1] + valid[middle]) / 2.0
    }

    /**
     * 单位碾磨面积投料密度（kg / 千 cm²）：投料量除以碾磨面积再折算到千平方厘米。
     * 面积为 0 的失败批次不参与；全失败时回 0，避免除零。
     */
    fun feedPerThousandArea(results: List<HerbmillformResult>): Double {
        val valid = results.filter { it.success && it.grindAreaCm2 > 0.0 }
        if (valid.isEmpty()) return 0.0
        val feedSum = valid.sumOf { it.feedKg }
        val areaSum = valid.sumOf { it.grindAreaCm2 }
        return feedSum / areaSum * 1000.0
    }

    /** 投料档位分桶：只统计成功批次；三档固定建键，缺档记 0。 */
    fun feedLevelCounts(results: List<HerbmillformResult>): Map<FeedLevel, Int> {
        val host = HerbmillformHost()
        val valid = results.filter { it.success }
        return FeedLevel.values().associateWith { level ->
            valid.count { host.assessFeedLevel(it.feedKg) == level }
        }
    }

    /** 找出粉率最低的成功批次；无成功批次回 null，由调用方判空留痕。 */
    fun lowestYieldResult(results: List<HerbmillformResult>): HerbmillformResult? {
        return results.filter { it.success }.minByOrNull { it.yieldRate }
    }
}
