package io.legado.app.core.host.zhushaform

import kotlin.math.exp

/**
 * 单环计算结果：合法时携带形态指标，非法时 metrics 为空、错误码指明原因。
 * 为什么 metrics 可空而不是给默认值：非法采样参与平均会污染统计快照，空值由调用方按错误码兜底。
 */
data class FormResult(
    val issue: RingIssue,
    val metrics: RingMetrics?
)

/**
 * 由采样环推出的纸面形态指标，供墨爆粒子与暖金渲染使用。
 * sharpness 边缘锐度 [0,1]；haloRadius 外晕半径；centerDensity 中心浓度 [0,1]。
 * contrast 为环心与环边的墨色落差代理；spreadRatio 为外晕相对主环的扩张比例。
 */
data class RingMetrics(
    val sharpness: Double,
    val haloRadius: Double,
    val centerDensity: Double,
    val contrast: Double,
    val spreadRatio: Double
)

/**
 * 锐度三档：利（边缘利落）、润（边缘丰润）、洇（边缘已散开）。
 * 档位阈值取自纸面经验：0.6 以上视为利，0.3 到 0.6 为润，0.3 以下为洇。
 */
enum class SharpnessBand(val label: String) {
    LI("利"),
    RUN("润"),
    YIN("洇")
}

/**
 * 形态计算状态机：校验 → 指标计算 → 分档 → 结果封装，顺序固定。
 * 为什么不把校验并入计算函数：非法输入在计算前就被拦下，避免除零、NaN 扩散到下游统计。
 */
class ZhushaformHost {

    /**
     * 分析单个采样环。
     * 越界输入返回错误码与空 metrics，不抛异常；合法输入返回全套形态指标。
     */
    fun analyze(sample: InkRingSample): FormResult {
        val validated = RingValidator.validate(sample)
        if (!validated.isValid) {
            return FormResult(validated.issue, null)
        }
        return FormResult(RingIssue.OK, compute(validated.sample))
    }

    /** 批量分析：保留原始顺序，非法项原样进入结果列表，由 Stats 层分类汇总。 */
    fun analyzeAll(samples: List<InkRingSample>): List<FormResult> {
        return samples.map { analyze(it) }
    }

    /** 锐度分档：纯函数，同一指标永远落入同一档，供 Stats 按档计数。 */
    fun bandOf(metrics: RingMetrics): SharpnessBand {
        return when {
            metrics.sharpness >= 0.6 -> SharpnessBand.LI
            metrics.sharpness >= 0.3 -> SharpnessBand.RUN
            else -> SharpnessBand.YIN
        }
    }

    /**
     * 指标计算（纯函数）。
     * REF_RADIUS 为参考环半径：半径达到该值时聚拢效应衰减到约 1/e。
     * HALO_FACTOR 为外晕扩张系数：墨越浓，环外向四周洇开的幅度越大。
     */
    private fun compute(sample: InkRingSample): RingMetrics {
        val refRadius = RingBounds.REF_RADIUS
        val haloFactor = RingBounds.HALO_FACTOR

        // 锐度：半径越大墨越摊薄、边缘越钝；不透明度为锐度提供基底，相乘后截回 [0,1]。
        val sharpness = clamp01(sample.opacity * exp(-sample.radius / refRadius))

        // 外晕半径：以原半径为底，再按不透明度叠加一圈洇开距离；不透明度为 0 时外晕与主环等宽。
        val haloRadius = sample.radius * (1.0 + haloFactor * sample.opacity)

        // 中心浓度：环心留存墨量随半径衰减，但衰减比锐度更慢，符合“外圈散、中心聚”的纸面经验。
        val centerDensity = clamp01(sample.opacity * exp(-sample.radius / (refRadius * 1.5)))

        // 对比度代理：中心浓度与边缘残留之差，边缘残留按中心浓度的三成估算。
        val contrast = clamp01(centerDensity - centerDensity * 0.3)

        // 扩张比例：半径为 0 时外晕无从对比，比例记 0，避免除零得到无穷大。
        val spreadRatio = if (sample.radius > RingBounds.EPSILON) {
            haloRadius / sample.radius
        } else {
            0.0
        }

        return RingMetrics(sharpness, haloRadius, centerDensity, contrast, spreadRatio)
    }

    /** 截断到 [0,1]：所有对外暴露的浓度类指标统一过一遍，防止浮点误差越界。 */
    private fun clamp01(value: Double): Double {
        return value.coerceIn(RingBounds.OPACITY_MIN, RingBounds.OPACITY_MAX)
    }
}
