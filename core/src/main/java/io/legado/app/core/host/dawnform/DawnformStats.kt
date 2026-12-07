package io.legado.app.core.host.dawnform

import kotlin.math.maxOf
import kotlin.math.minOf

/**
 * 一日形态统计量：把采样按地上 / 地平 / 地下分组计数，并算有限高度角均值与起伏幅度。
 * 统计只读不写，非法采样在 Host 层已拦截；这里仍只累计有限值，防御性兜底。
 */

/** 形态统计结果；计数与均值都给确定值，均值无有限采样时为 NaN 而不是 null。 */
data class FormStats(
    val sampleCount: Int,
    val aboveCount: Int,
    val horizonCount: Int,
    val belowCount: Int,
    val meanAltitude: Double,
    val maxAltitude: Double,
    val minAltitude: Double,
    val coverageRatio: Double,
    val trustable: Boolean,
) {
    companion object {
        /** 空兜底：计数归零、均值与极值 NaN、覆盖率 0，保证字段非空。 */
        fun empty(): FormStats = FormStats(
            sampleCount = 0,
            aboveCount = 0,
            horizonCount = 0,
            belowCount = 0,
            meanAltitude = Double.NaN,
            maxAltitude = Double.NaN,
            minAltitude = Double.NaN,
            coverageRatio = 0.0,
            trustable = false,
        )
    }
}

/** 统计计算器：与 Host 解耦，可对任意一批采样单独跑分布。 */
class DawnformStats {

    /**
     * 汇总采样分布。
     * 分组口径：altitude > 0 记地上，== 0 记地平，< 0 记地下；三者互斥且穷尽。
     * 覆盖率 = 地上条数 / 总条数，只作采样倾向参考，不替代 Host 的昼长。
     */
    fun summarize(samples: List<SolarSample>, result: FormResult): FormStats {
        if (samples.isEmpty()) return FormStats.empty()

        var above = 0
        var horizon = 0
        var below = 0
        var finiteSum = 0.0
        var finiteCount = 0
        var maxAlt = Double.NaN
        var minAlt = Double.NaN

        for (sample in samples) {
            // 先按符号分组；非有限值不计入均值，但仍计入总数，保证计数对账等于总数。
            when (sample.horizonSide()) {
                1 -> above++
                0 -> horizon++
                else -> below++
            }
            if (sample.altitudeFinite()) {
                finiteSum += sample.altitude
                finiteCount++
                maxAlt = if (maxAlt.isNaN()) sample.altitude else maxOf(maxAlt, sample.altitude)
                minAlt = if (minAlt.isNaN()) sample.altitude else minOf(minAlt, sample.altitude)
            }
        }

        val mean = if (finiteCount == 0) Double.NaN else finiteSum / finiteCount
        val coverage = above.toDouble() / samples.size.toDouble()
        // 仅当 Host 判 OK 且计数对账一致时，统计量才算可信。
        val reconciled = above + horizon + below == samples.size
        return FormStats(
            sampleCount = samples.size,
            aboveCount = above,
            horizonCount = horizon,
            belowCount = below,
            meanAltitude = mean,
            maxAltitude = maxAlt,
            minAltitude = minAlt,
            coverageRatio = coverage,
            trustable = result.isOk && reconciled,
        )
    }

    /** 地上占比：外部展示时直接读，避免重复除法；无样本回 0。 */
    fun aboveRatio(stats: FormStats): Double = ratio(stats.aboveCount, stats.sampleCount)

    /** 地下占比：与地上占比对照，判断采样是否偏向夜间。 */
    fun belowRatio(stats: FormStats): Double = ratio(stats.belowCount, stats.sampleCount)

    /** 地平占比：恰为 0 的采样份额。 */
    fun horizonRatio(stats: FormStats): Double = ratio(stats.horizonCount, stats.sampleCount)

    /** 起伏幅度：最高减最低；无有限值回 NaN，不伪造 0。 */
    fun amplitude(stats: FormStats): Double =
        if (stats.maxAltitude.isNaN() || stats.minAltitude.isNaN()) Double.NaN
        else stats.maxAltitude - stats.minAltitude

    /** 是否昼夜混合：地上与地下都有采样才记混合，纯一边不算。 */
    fun isMixed(stats: FormStats): Boolean = stats.aboveCount > 0 && stats.belowCount > 0

    /** 通用占比除数保护：总数为 0 时回 0。 */
    private fun ratio(part: Int, total: Int): Double =
        if (total == 0) 0.0 else part.toDouble() / total.toDouble()
}
