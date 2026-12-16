package io.legado.app.core.text.layout.transition

import kotlin.math.pow

/**
 * 转场缓动族：线性、减速（ease-out 二次）、过冲（ease-out back）。
 *
 * 〔为什么分三族〕淡入要稳（EASE_OUT 起快收慢，标题落定不飘）；进度对位可用 LINEAR；
 * 收束前想有一点回弹余韵用 OVERSHOOT。曲线只算位移比例，不绑透明度 / 位移端点。
 *
 * 〔值域口径〕LINEAR / EASE_OUT 输出恒在 [0,1]；OVERSHOOT 允许略微超过 1（回弹特性），
 * 但硬钳到 [OVERSHOOT_CEILING]，超出即标 [Result.clamped]。过冲若不钳，会把字身短暂
 * 推出落位格，底层正文从字身边缝里透出露白；接线层仍须按内容底色兜底，不能假设输出恒 ≤1。
 */
enum class Easing {
    LINEAR,
    EASE_OUT,
    OVERSHOOT;

    /**
     * 采样结果。
     *
     * @property value 缓动后比例；OVERSHOOT 可略超 1，受 ceiling 约束。
     * @property clamped 入参 t 越界，或 OVERSHOOT 输出触顶被钳时为 true。
     */
    data class Result(
        val value: Double,
        val clamped: Boolean,
    )

    companion object {
        /** OVERSHOOT 输出硬上界：超过说明回弹参数失真，钳住不放。 */
        const val OVERSHOOT_CEILING: Double = 1.2

        /** back 曲线回弹系数 c1；标准 easeOutBack 取值，峰值约 1.10，属轻微过冲。 */
        private const val BACK_C1: Double = 1.70158

        /**
         * 采样缓动曲线。
         *
         * @param kind 缓动族。
         * @param t 段内进度 0..1；越界钳入并标 clamped；非有限值按 0 收口。
         * @param ceiling OVERSHOOT 输出上界；默认 [OVERSHOOT_CEILING]，仅为坏参数留收口口。
         */
        fun ease(kind: Easing, t: Double, ceiling: Double = OVERSHOOT_CEILING): Result {
            var clamped = false
            val x = when {
                !t.isFinite() -> {
                    clamped = true
                    0.0
                }
                t < 0.0 -> {
                    clamped = true
                    0.0
                }
                t > 1.0 -> {
                    clamped = true
                    1.0
                }
                else -> t
            }

            val raw = when (kind) {
                LINEAR -> x
                EASE_OUT -> 1.0 - (1.0 - x) * (1.0 - x)
                OVERSHOOT -> backOut(x)
            }

            val value = if (kind == OVERSHOOT && raw > ceiling) {
                clamped = true
                ceiling
            } else {
                raw
            }
            return Result(value, clamped)
        }

        /** ease-out back：首尾精确 0 / 1，中段越过 1 再回落。 */
        private fun backOut(x: Double): Double {
            if (x <= 0.0) return 0.0
            if (x >= 1.0) return 1.0
            val c3 = BACK_C1 + 1.0
            val dx = x - 1.0
            return 1.0 + c3 * dx.pow(3.0) + BACK_C1 * dx.pow(2.0)
        }
    }
}
