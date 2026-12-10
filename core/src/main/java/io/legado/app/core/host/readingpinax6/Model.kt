package io.legado.app.core.host.readingpinax6

/**
 * 简牍签条与间距只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param slips 签条读数，有效区间 [0, 36]
 * @param gap 间距读数，有效区间 [0, 10]
 */
data class SlipStepModel(
    val slips: Int = 0,
    val gap: Int = 0,
)

/**
 * 简牍签条事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipStepEvent.Reset，不带括号。
 */
sealed class SlipStepEvent {

    /** 直接设定签条/间距；越界一律钳制到区间内，不抛异常。 */
    data class Fit(val slips: Int, val gap: Int) : SlipStepEvent()

    /** 签条增量；可为负，不拒绝，越界钳制。 */
    data class ShiftSlips(val delta: Int) : SlipStepEvent()

    /** 间距增量；可为负，不拒绝，越界钳制。 */
    data class ShiftGap(val delta: Int) : SlipStepEvent()

    /** 回到全零初始态。 */
    object Reset : SlipStepEvent()
}
