package io.legado.app.core.host.duskform

import io.legado.app.core.host.duskform.SolarFormConst.TWILIGHT_DEGREE
import kotlin.math.sqrt

/**
 * 形态统计结果；空态下各计数值为 0，双精度统计量为 NaN，不返回 null。
 */
data class SolarFormSummary(
    val sampleCount: Int,
    val validCount: Int,
    val meanAltitude: Double,
    val minAltitude: Double,
    val maxAltitude: Double,
    val medianAltitude: Double,
    val stdDevAltitude: Double,
    val aboveHorizonCount: Int,
    val aboveRatio: Double,
    val twilightCount: Int,
    val spanMinutes: Int,
    val samplesPerHour: Double
)

/**
 * 形态统计 Host：对采样做描述性汇总，纯函数，重复调用结果一致。
 * NaN 样本不参与均值与极值计算，但计入总条数，便于上层识别数据缺口。
 */
class SolarFormStats {

    /**
     * 汇总入口：先剥离 NaN，再在有效样本上累加均值、中位数、标准差、极值与分类计数。
     * 有效样本为空时返回确定默认值，不抛异常。
     */
    fun summarize(samples: List<SolarSample>): SolarFormSummary {
        val total = samples.size
        val valid = samples.filter { it.altitude.isFinite() }
        if (valid.isEmpty()) {
            return SolarFormSummary(
                total, 0, Double.NaN, Double.NaN, Double.NaN,
                Double.NaN, Double.NaN, 0, Double.NaN, 0, 0, Double.NaN
            )
        }
        val altitudes = valid.map { it.altitude }.sorted()
        var sum = 0.0
        var min = altitudes.first()
        var max = altitudes.last()
        var above = 0
        var twilight = 0
        for (s in valid) {
            sum += s.altitude
            if (s.altitude > 0.0) above++
            if (s.altitude >= TWILIGHT_DEGREE) twilight++
        }
        val mean = sum / valid.size
        val median = medianOf(altitudes)
        val variance = valid.map { (it.altitude - mean) * (it.altitude - mean) }.average()
        val stdDev = sqrt(variance)
        val aboveRatio = above.toDouble() / valid.size
        val span = valid.maxOf { it.minute } - valid.minOf { it.minute }
        val perHour = if (span > 0) valid.size.toDouble() / (span / 60.0) else Double.NaN
        return SolarFormSummary(
            total,
            valid.size,
            mean,
            min,
            max,
            median,
            stdDev,
            above,
            aboveRatio,
            twilight,
            span,
            perHour
        )
    }

    /** 中位数：奇数取中间值，偶数取中间两值平均；空列表由调用方兜底。 */
    private fun medianOf(sorted: List<Double>): Double {
        val n = sorted.size
        return if (n % 2 == 1) {
            sorted[n / 2]
        } else {
            (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
        }
    }
}
