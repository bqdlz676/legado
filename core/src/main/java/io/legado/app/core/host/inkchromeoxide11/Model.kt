package io.legado.app.core.host.inkchromeoxide11

/**
 * 铬灰中位数滤波只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chrome 铬灰读数，有效区间 [0, 10]
 * @param sampleMilli 本次样本折算毫秒值，按钳制后的 chrome 计算，区间 [0, 10000]
 * @param medianMilli 窗口内最近 3 样本的中位数；1 条取本身，2 条取中间两数整除 2 的均值
 * @param windowCount 当前窗口内样本条数（1..3）
 */
data class ChromeMedianModel(
    val chrome: Int = 0,
    val sampleMilli: Int = 0,
    val medianMilli: Int = 0,
    val windowCount: Int = 0,
)

/**
 * 铬灰中位数事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeMedianEvent.Reset，不带括号。
 */
sealed class ChromeMedianEvent {

    /** 推入一个铬灰样本；可为负或越界，越界钳制到 [0, 10]。 */
    data class Feed(val raw: Int) : ChromeMedianEvent()

    /** 清空样本窗口并回到全零初始态。 */
    object Reset : ChromeMedianEvent()
}
