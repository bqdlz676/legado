package io.legado.app.core.host.flambeform

// Stats 对一批形制输出做聚合：合法样参与均值与分档，非法样单独计数，不混入均值。
// 为什么非法样剔除出均值：越界样本的兜底值是钳制值，参与平均会拉偏真实窑况判断。
// 适用条件：输入为 Host.evaluate 的产物；纯函数，重复调用结果一致。

/** 批次聚合结果。合法计数与非法计数分开，便于报表区分“可用样本”与“待复测样本”。 */
data class FlambeFormBatchSummary(
    val validCount: Int,
    val invalidCount: Int,
    val avgDepth: Double,
    val maxDripRisk: Double,
    val meanColorDiff: Double,
    val shallowCount: Int,
    val mediumCount: Int,
    val deepCount: Int
)

/** 形制聚合器。分档阈值写在内部常量处，改口径只动这里。 */
class FlambeFormStats {

    /** 呈色深度浅档上界：对齐中档下沿，与枚举阈值单源。 */
    private val shallowCap = FlambeDepthBand.MID.lowerBound
    /** 呈色深度中档上界：对齐深档下沿，与枚举阈值单源。 */
    private val mediumCap = FlambeDepthBand.DEEP.lowerBound

    /** 汇总整批输出；空批返回全零摘要，不抛异常、不除零。 */
    fun summarize(outputs: List<FlambeFormOutput>): FlambeFormBatchSummary {
        val valid = outputs.filter { it.errorCode == FlambeFormError.OK }
        val invalid = outputs.size - valid.size

        if (valid.isEmpty()) {
            return FlambeFormBatchSummary(0, invalid, 0.0, 0.0, 0.0, 0, 0, 0)
        }

        val avgDepth = valid.map { it.colorDepth }.average()
        val maxDrip = valid.maxOf { it.dripRisk }
        val meanDiff = valid.map { it.colorDiffRange }.average()

        // 分档只看合法样的呈色深度；阈值闭区间，落在 33.0 记中档、66.0 记深档。
        var shallow = 0
        var medium = 0
        var deep = 0
        for (item in valid) {
            when {
                item.colorDepth <= shallowCap -> shallow += 1
                item.colorDepth <= mediumCap -> medium += 1
                else -> deep += 1
            }
        }

        return FlambeFormBatchSummary(
            validCount = valid.size,
            invalidCount = invalid,
            avgDepth = round2(avgDepth),
            maxDripRisk = round2(maxDrip),
            meanColorDiff = round2(meanDiff),
            shallowCount = shallow,
            mediumCount = medium,
            deepCount = deep
        )
    }

    /** 流釉风险偏高样计数：阈值 60 视为淌釉风险样，供筛样参考。 */
    fun highRiskCount(outputs: List<FlambeFormOutput>, threshold: Double = 60.0): Int {
        return outputs.count { it.errorCode == FlambeFormError.OK && it.dripRisk >= threshold }
    }

    /** 色差离散度：合法样色差范围的极差；空批或单样返回 0。 */
    fun colorDiffSpread(outputs: List<FlambeFormOutput>): Double {
        val valid = outputs.filter { it.errorCode == FlambeFormError.OK }
        if (valid.size <= 1) return 0.0
        val lo = valid.minOf { it.colorDiffRange }
        val hi = valid.maxOf { it.colorDiffRange }
        return round2(hi - lo)
    }

    /** 深度四档计数；非法样不计入任何一档，键集合固定为四档，缺档记 0。 */
    fun depthBandCounts(outputs: List<FlambeFormOutput>): Map<FlambeDepthBand, Int> {
        val valid = outputs.filter { it.errorCode == FlambeFormError.OK }
        return FlambeDepthBand.values().associateWith { band ->
            valid.count { depthBandOf(it.colorDepth) == band }
        }
    }

    /** 风险四档计数；与深度档同一套闭区间口径，便于报表并排展示。 */
    fun riskBandCounts(outputs: List<FlambeFormOutput>): Map<FlambeDripBand, Int> {
        val valid = outputs.filter { it.errorCode == FlambeFormError.OK }
        return FlambeDripBand.values().associateWith { band ->
            valid.count { dripBandOf(it.dripRisk) == band }
        }
    }

    /** 合法样深度中位数；空批返回 0，单样返回其自身值。 */
    fun medianDepth(outputs: List<FlambeFormOutput>): Double {
        val valid = outputs.filter { it.errorCode == FlambeFormError.OK }
        if (valid.isEmpty()) return 0.0
        val sorted = valid.map { it.colorDepth }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 色差最宽的前 n 个合法样；n 非正返回空列表，超过样数按样数截断。 */
    fun widestDiffSamples(outputs: List<FlambeFormOutput>, n: Int): List<FlambeFormOutput> {
        if (n <= 0) return emptyList()
        return outputs.filter { it.errorCode == FlambeFormError.OK }
            .sortedByDescending { it.colorDiffRange }
            .take(n)
    }

    /** 合法样占比；空批返回 0，供批次合格率展示。 */
    fun validRatio(outputs: List<FlambeFormOutput>): Double {
        if (outputs.isEmpty()) return 0.0
        val valid = outputs.count { it.errorCode == FlambeFormError.OK }
        return round2(valid.toDouble() / outputs.size)
    }

    private fun depthBandOf(depth: Double): FlambeDepthBand {
        return when {
            depth >= FlambeDepthBand.RICH.lowerBound -> FlambeDepthBand.RICH
            depth >= FlambeDepthBand.DEEP.lowerBound -> FlambeDepthBand.DEEP
            depth >= FlambeDepthBand.MID.lowerBound -> FlambeDepthBand.MID
            else -> FlambeDepthBand.PALE
        }
    }

    private fun dripBandOf(risk: Double): FlambeDripBand {
        return when {
            risk >= FlambeDripBand.SEVERE.lowerBound -> FlambeDripBand.SEVERE
            risk >= FlambeDripBand.HIGH.lowerBound -> FlambeDripBand.HIGH
            risk >= FlambeDripBand.MEDIUM.lowerBound -> FlambeDripBand.MEDIUM
            else -> FlambeDripBand.LOW
        }
    }

    private fun round2(value: Double): Double {
        return kotlin.math.round(value * 100.0) / 100.0
    }
}
