package io.legado.app.core.host.tideform

import kotlin.math.sqrt

/**
 * 水位序列的描述性统计。
 *
 * 为什么独立成包内第二个模型：形态 Host 只回答“周期、振幅、相位”，
 * 而均值、极差、升降次数等是分级、兜底等下游模块也要复用的基础量，
 * 单列一份避免每个模块各算一遍导致口径漂移。
 */
data class FormStats(
    val count: Int,
    val nanCount: Int,
    val mean: Double,
    val max: Double,
    val min: Double,
    val range: Double,
    val stdDev: Double,
    val riseCount: Int,
    val fallCount: Int,
    val crestIndex: Int,
    val troughIndex: Int
) {
    companion object {
        /** 全空时的零值统计：所有计数为 0、数值为 0，绝不返回 null */
        val EMPTY = FormStats(
            count = 0,
            nanCount = 0,
            mean = 0.0,
            max = 0.0,
            min = 0.0,
            range = 0.0,
            stdDev = 0.0,
            riseCount = 0,
            fallCount = 0,
            crestIndex = -1,
            troughIndex = -1
        )
    }
}

/**
 * 描述性统计计算器。
 *
 * 计算口径：
 * - 均值、极值只在有限水位上统计；NaN 计入 nanCount 后剔除。
 * - 标准差用总体口径（除以 n），因为这里描述的是已观测到的这段序列本身，
 *   不是抽样推断，除以 n-1 会高估离散度。
 * - 升降次数按相邻两个有限样本比较；相等不计升也不计降。
 * - crestIndex / troughIndex 取首个极值出现的位置，-1 表示无有效样本。
 */
object FormStatsCalculator {

    /** 容差：相邻水位差小于该值视为持平，避免浮点噪声被误判成一次升降 */
    private const val EPS = 1e-9

    fun compute(samples: List<WaterLevelSample>): FormStats {
        if (samples.isEmpty()) {
            return FormStats.EMPTY
        }

        val finite = samples.filter { levelFinite(it.level) }
        val nanCount = samples.size - finite.size
        if (finite.isEmpty()) {
            return FormStats.EMPTY.copy(count = samples.size, nanCount = nanCount)
        }

        var sum = 0.0
        var max = Double.NEGATIVE_INFINITY
        var min = Double.POSITIVE_INFINITY
        var crestIndex = -1
        var troughIndex = -1
        var riseCount = 0
        var fallCount = 0

        finite.forEachIndexed { index, sample ->
            sum += sample.level
            if (sample.level > max) {
                max = sample.level
                crestIndex = index
            }
            if (sample.level < min) {
                min = sample.level
                troughIndex = index
            }
            if (index > 0) {
                val prev = finite[index - 1].level
                val diff = sample.level - prev
                if (diff > EPS) {
                    riseCount += 1
                } else if (diff < -EPS) {
                    fallCount += 1
                }
            }
        }

        val mean = sum / finite.size
        var varianceSum = 0.0
        finite.forEach { sample ->
            val delta = sample.level - mean
            varianceSum += delta * delta
        }
        val stdDev = sqrt(varianceSum / finite.size)

        return FormStats(
            count = finite.size,
            nanCount = nanCount,
            mean = mean,
            max = max,
            min = min,
            range = max - min,
            stdDev = stdDev,
            riseCount = riseCount,
            fallCount = fallCount,
            crestIndex = crestIndex,
            troughIndex = troughIndex
        )
    }
}
