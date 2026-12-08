package io.legado.app.core.host.inkchromeoxide15

/**
 * 铬面镀层与胎体只读状态。
 *
 * 为什么全 val：Model 不可变，每次 Push 都产出新实例，外部拿不到可变内部。
 *
 * @param chrome 镀层读数，有效区间 [0, 10]
 * @param body 胎体读数，有效区间 [0, 5]
 * @param chromeClamped 最近一次 Push 中 chrome 被钳到域内的标记
 * @param bodyClamped 最近一次 Push 中 body 被钳到域内的标记
 */
data class ChromeBodyProductModel(
    val chrome: Int = 0,
    val body: Int = 0,
    val chromeClamped: Boolean = false,
    val bodyClamped: Boolean = false,
)

/**
 * 铬面乘积事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeBodyProductEvent.Reset，不带括号。
 */
sealed class ChromeBodyProductEvent {

    /** 同时投递镀层/胎体两个读数；越界各自钳制到域内。 */
    data class Push(val chrome: Int, val body: Int) : ChromeBodyProductEvent()

    /** 回到全零初始态（计数与最近值一并清零）。 */
    object Reset : ChromeBodyProductEvent()
}
