package io.legado.app.core.text.layout.motion

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * 翻页 / 停驻复用的缓动族：线性、减速（ease-out 二次）、弹性（ease-out 弹簧）。
 *
 * 口径：[sample] 入参 t 越界或非有限值先钳到 0..1；三种缓动首尾都取 0 与 1，
 * 保证动画起终点对齐页面真实位置。弹性段允许过冲（弹簧回弹的特性），过冲幅度受
 * [ELASTIC_OVERSHOOT_CEILING] 约束；过冲会把相邻页内容短暂带出版心，接线层须按
 * 内容底色兜底，不能假设弹性输出恒在 [0,1]。
 */
enum class Easing {
    LINEAR,
    DECELERATE,
    ELASTIC;

    /** 弹性缓动输出的合法上界：超出此值说明弹簧参数被改坏，接线层可据此降级。 */
    val elasticOvershootCeiling: Double get() = ELASTIC_OVERSHOOT_CEILING

    /**
     * 采样缓动曲线。
     *
     * @param t 进度实数 0..1；越界钳入，非有限值按 0 收口。
     * @return 缓动后位移比例；线性与减速在 [0,1] 内，弹性可小幅过冲但首尾精确为 0 / 1。
     */
    fun sample(t: Double): Double {
        val x = if (t.isFinite()) t.coerceIn(0.0, 1.0) else 0.0
        return when (this) {
            LINEAR -> x
            DECELERATE -> 1.0 - (1.0 - x) * (1.0 - x)
            ELASTIC -> elasticOut(x)
        }
    }

    private fun elasticOut(x: Double): Double {
        if (x <= 0.0) return 0.0
        if (x >= 1.0) return 1.0
        val period = 0.3
        val phase = period / 4.0
        val damping = 2.0.pow(-10.0 * x)
        val wave = sin((x - phase) * (2.0 * PI) / period)
        return 1.0 + damping * wave
    }

    companion object {
        /** 弹性过冲合法上界（含）；本参数实测峰值约 1.37，留余量取 1.40。 */
        const val ELASTIC_OVERSHOOT_CEILING: Double = 1.40
    }
}
