package io.legado.app.core.host.inkchromeoxide6

/**
 * 铬面成色与胎体只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chrome 铬面读数，有效区间 [0, 10]
 * @param body 胎体读数，有效区间 [0, 5]
 */
data class ChromeBodyModel(
    val chrome: Int = 0,
    val body: Int = 0,
)

/**
 * 铬面胎体事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeBodyEvent.Reset，不带括号。
 */
sealed class ChromeBodyEvent {

    /** 直接设定铬面/胎体；越界一律钳制到区间内，不抛异常。 */
    data class Fit(val chrome: Int, val body: Int) : ChromeBodyEvent()

    /** 铬面增量；可为负，不拒绝，越界钳制。 */
    data class ShiftChrome(val delta: Int) : ChromeBodyEvent()

    /** 胎体增量；可为负，不拒绝，越界钳制。 */
    data class ShiftBody(val delta: Int) : ChromeBodyEvent()

    /** 回到全零初始态。 */
    object Reset : ChromeBodyEvent()
}
