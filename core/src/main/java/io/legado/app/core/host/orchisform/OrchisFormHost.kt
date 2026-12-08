package io.legado.app.core.host.orchisform

import kotlin.math.abs

/**
 * 兰纹形态主机：把一组样本的间距与角度归一化为对称轴、重复周期与密度。
 *
 * 纯 JVM、纯计算；nowMs 由调用方注入，主机不持有可变时钟。
 * 校验口径：非法入参返回 Failed 并附首个违规下标，绝不抛异常、绝不返回 null。
 */
class OrchisFormHost {

    private companion object {
        /** 少于此条数无法判对称，降级提示而不是判失败。 */
        const val MIN_SAMPLES = 3

        /** 平均间距小于 1 毫米视为极密，密度虽可算但工艺上需提示。 */
        const val DENSE_GAP = 1.0

        /** 镜像配对与旋转等分的角度容差（度），吸收描样误差。 */
        const val ANGLE_TOLERANCE = 5.0

        /** 单批样本条数上限，防止极端输入拖垮众数统计。 */
        const val MAX_SAMPLES = 10000
    }

    /**
     * 由样本列表归一化形态。
     *
     * @param samples 纹样样本；空列表记空态，越界 / NaN 记失败。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun analyze(samples: List<FormSample>, nowMs: Long): FormState {
        if (samples.isEmpty()) {
            return FormState.Empty(
                reason = "sample_list_empty",
                suggestion = "纹样样本为空：请先描入若干兰纹样本，再判形态。",
                nowMs = nowMs,
            )
        }
        if (samples.size > MAX_SAMPLES) {
            return FormState.Failed(
                reason = "sample_count_overflow",
                index = MAX_SAMPLES,
                nowMs = nowMs,
            )
        }

        // 逐条校验：先查 NaN 与越界，定位到首个违规样本，避免下游除零或产生无穷值。
        for ((i, s) in samples.withIndex()) {
            if (s.gap.isNaN()) return FormState.Failed("gap_nan", i, nowMs)
            if (s.gap.isInfinite()) return FormState.Failed("gap_infinite", i, nowMs)
            if (s.gap < 0.0) return FormState.Failed("gap_negative", i, nowMs)
            if (s.angle.isNaN()) return FormState.Failed("angle_nan", i, nowMs)
            if (s.angle < 0 || s.angle >= 360.0) {
                return FormState.Failed("angle_out_of_range", i, nowMs)
            }
        }

        val meanGap = samples.map { it.gap }.sum() / samples.size
        if (meanGap <= 0.0) {
            // 间距全为 0 时密度无定义：保留样本数，形态降级提示，不除出无穷值。
            val model = FormModel(
                sampleCount = samples.size,
                meanGap = 0.0,
                repeatPeriod = 0.0,
                density = 0.0,
                symmetry = SymmetryKind.NONE,
                angleSpread = 0.0,
                nowMs = nowMs,
            )
            return FormState.Degraded(model = model, reason = "gap_all_zero")
        }

        val repeatPeriod = modeGap(samples)
        val density = samples.size / meanGap
        val angles = samples.map { it.angle }
        val spread = (angles.maxOrNull() ?: 0.0) - (angles.minOrNull() ?: 0.0)
        val symmetry = detectSymmetry(angles)
        val model = FormModel(
            sampleCount = samples.size,
            meanGap = meanGap,
            repeatPeriod = repeatPeriod,
            density = density,
            symmetry = symmetry,
            angleSpread = spread,
            nowMs = nowMs,
        )

        if (samples.size < MIN_SAMPLES) return FormState.Degraded(model, "too_few_samples")
        if (meanGap < DENSE_GAP) return FormState.Degraded(model, "samples_too_dense")
        return FormState.Ready(model)
    }

    /** 重复周期取众数间距；并列时取较小值，保证同一输入复算结果一致。 */
    private fun modeGap(samples: List<FormSample>): Double {
        val counts = samples.groupingBy { it.gap }.eachCount()
        val top = counts.maxByOrNull { it.value } ?: return 0.0
        return counts.filter { it.value == top.value }.keys.minOrNull() ?: top.key
    }

    /** 对称判定：先镜像（两角和≈180°成对），再旋转（至少三个等距朝向），否则无对称。 */
    private fun detectSymmetry(angles: List<Double>): SymmetryKind {
        if (isMirror(angles)) return SymmetryKind.MIRROR
        if (isRotational(angles)) return SymmetryKind.ROTATIONAL
        return SymmetryKind.NONE
    }

    /** 镜像判定：每个朝向角都能找到一个关于 180° 对称的配对角。 */
    private fun isMirror(angles: List<Double>): Boolean {
        for (a in angles) {
            val target = 180.0 - a
            val matched = angles.any { abs(it - target) <= ANGLE_TOLERANCE }
            if (!matched) return false
        }
        return angles.isNotEmpty()
    }

    /** 旋转判定：去重后的朝向角把圆周等分，相邻差彼此接近且首尾绕回 360° 闭合。 */
    private fun isRotational(angles: List<Double>): Boolean {
        val distinct = angles.distinct().sorted()
        if (distinct.size < 3) return false
        val diffs = distinct.zipWithNext { a, b -> b - a } +
            (360.0 - distinct.last() + distinct.first())
        val mean = diffs.sum() / diffs.size
        if (mean <= 0) return false
        return diffs.all { abs(it - mean) <= ANGLE_TOLERANCE }
    }
}
