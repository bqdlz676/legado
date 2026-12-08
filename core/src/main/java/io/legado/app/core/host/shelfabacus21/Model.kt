package io.legado.app.core.host.shelfabacus21

/**
 * 轨距线性加权窗只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param rail 轨距读数，有效区间 [0, 20]
 * @param sampleMilli 本次钳位后样本折算的毫秒值（rail * 500）
 */
data class RailWeightedWindowModel(
    val rail: Int = 0,
    val sampleMilli: Int = 0,
)

/**
 * 轨距加权窗事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 RailWeightedWindowEvent.Reset，不带括号。
 */
sealed class RailWeightedWindowEvent {

    /** 投递一个轨距读数；越界钳到 [0, 20]，用钳后值折算 sampleMilli。 */
    data class Sample(val rail: Int) : RailWeightedWindowEvent()

    /** 清空窗口，回到全零初始态。 */
    object Reset : RailWeightedWindowEvent()
}
