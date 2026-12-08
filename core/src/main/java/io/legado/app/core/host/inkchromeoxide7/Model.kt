package io.legado.app.core.host.inkchromeoxide7

/**
 * 铬滑滑动窗口只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chrome 铬面读数，有效区间 [0, 10]
 * @param slip 滑移读数，有效区间 [0, 6]
 * @param sampleMilli 当前样本折算毫秒值，有效区间 [0, 10000]
 * @param avgMilli 最近 3 样本窗口均值（四舍五入到整数），窗口为空归 0
 * @param peakMilli 最近 3 样本窗口峰值，窗口为空归 0；旧样本被挤出后峰值随之下落
 * @param windowCount 窗口当前条数，区间 [0, 3]
 */
data class ChromeSlipWindowModel(
    val chrome: Int = 0,
    val slip: Int = 0,
    val sampleMilli: Int = 0,
    val avgMilli: Int = 0,
    val peakMilli: Int = 0,
    val windowCount: Int = 0,
)

/**
 * 铬滑滑动窗口事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeSlipWindowEvent.Reset，不带括号。
 */
sealed class ChromeSlipWindowEvent {

    /** 推入一个样本；入参越界钳制到域内，不拒绝。 */
    data class Push(val chrome: Int, val slip: Int) : ChromeSlipWindowEvent()

    /** 清空窗口，均值/峰值/条数全部归零。 */
    object Reset : ChromeSlipWindowEvent()
}
