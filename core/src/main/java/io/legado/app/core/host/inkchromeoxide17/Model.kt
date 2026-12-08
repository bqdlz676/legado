package io.legado.app.core.host.inkchromeoxide17

/**
 * 铬面线性加权窗只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chrome 铬面读数，有效区间 [0, 10]
 * @param sampleMilli 本次钳位后样本折算的毫秒值（chrome * 1000）
 */
data class ChromeWeightedWindowModel(
    val chrome: Int = 0,
    val sampleMilli: Int = 0,
)

/**
 * 铬面加权窗事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeWeightedWindowEvent.Reset，不带括号。
 */
sealed class ChromeWeightedWindowEvent {

    /** 投递一个铬面读数；越界钳到 [0, 10]，用钳后值折算 sampleMilli。 */
    data class Sample(val chrome: Int) : ChromeWeightedWindowEvent()

    /** 清空窗口，回到全零初始态。 */
    object Reset : ChromeWeightedWindowEvent()
}
