package io.legado.app.core.host.readingpinax16

/**
 * 签牌线性加权窗只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param slips 签牌读数，有效区间上界见 Host 钳制常量
 * @param sampleMilli 本次钳位后样本折算的毫秒值（slips * 250）
 */
data class SlipWeightedWindowModel(
    val slips: Int = 0,
    val sampleMilli: Int = 0,
)

/**
 * 签牌加权窗事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipWeightedWindowEvent.Reset，不带括号。
 */
sealed class SlipWeightedWindowEvent {

    /** 投递一个签牌读数；越界钳到域内，用钳后值折算 sampleMilli。 */
    data class Sample(val slips: Int) : SlipWeightedWindowEvent()

    /** 清空窗口，回到全零初始态。 */
    object Reset : SlipWeightedWindowEvent()
}
