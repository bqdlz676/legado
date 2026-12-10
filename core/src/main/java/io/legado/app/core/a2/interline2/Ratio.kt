package io.legado.app.core.a2.interline2

import kotlin.math.max
import kotlin.math.min

/**
 * 行距系数（纯 JVM 内核，零平台依赖）。
 * 为什么系数校验与行高联动分件：系数校验只回答「这个倍数在不在 1.0–2.0 区间」，
 * 行高联动还要叠上字号与版心高度；先把系数口径收口，联动件才能复用同一区间判断。
 */
object Ratio {

    /** 行距系数下限：单行高度不低于字号本身，密到字叠字不可读。 */
    const val MIN: Float = 1.0f

    /** 行距系数上限：再大段内会出现过大空白，段落视觉断裂。 */
    const val MAX: Float = 2.0f

    /**
     * 系数回执（不可变纯数据）。
     * @param input 入参系数；[invalid] 为 true 时原样带回。
     * @param ratio 钳到区间内的系数；invalid 时为 0。
     * @param clamped 输入越出 [MIN]–[MAX]，已钳到端点。
     * @param invalid 系数非有限或 ≤0；非正没有可乘的方向。
     */
    data class RatioHit(
        val input: Float,
        val ratio: Float,
        val clamped: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口系数校验。
     * @param input 行距系数；非有限或 ≤0 判 [RatioHit.invalid]。
     */
    fun resolve(input: Float): RatioHit {
        if (!input.isFinite() || input <= 0f) {
            return RatioHit(input = input, ratio = 0f, clamped = false, invalid = true)
        }
        val clamped = input < MIN || input > MAX
        val ratio = min(MAX, max(MIN, input))
        return RatioHit(input = input, ratio = ratio, clamped = clamped, invalid = false)
    }
}
