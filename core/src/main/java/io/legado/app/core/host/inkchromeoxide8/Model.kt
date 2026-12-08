package io.legado.app.core.host.inkchromeoxide8

/**
 * 铬灰洗涤只读状态（整数 EMA N=4 + 趋势）。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chrome 铬灰读数，有效区间 [0, 10]
 * @param wash 洗涤读数，有效区间 [0, 4]
 * @param emaMilli 样本毫秒数的整数指数滑动平均（N=4，旧值权重 3/4、新样本权重 1/4）
 * @param trend 相对上一次样本的趋势：升 1、降 -1、持平 0；首样本 0
 */
data class ChromeWashEmaModel(
    val chrome: Int = 0,
    val wash: Int = 0,
    val emaMilli: Int = 0,
    val trend: Int = 0,
)

/**
 * 铬灰洗涤事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeWashEmaEvent.Reset，不带括号。
 */
sealed class ChromeWashEmaEvent {

    /** 直接设定铬灰/洗涤；越界钳制到域内，不拒绝、不抛异常。 */
    data class Fit(val chrome: Int, val wash: Int) : ChromeWashEmaEvent()

    /** 铬灰增量；可为负，不拒绝，越界钳制。 */
    data class Widen(val delta: Int) : ChromeWashEmaEvent()

    /** 洗涤增量；可为负，不拒绝，越界钳制。 */
    data class Raise(val delta: Int) : ChromeWashEmaEvent()

    /** 回到全零初始态（ema、prevSample、trend 一并清空）。 */
    object Reset : ChromeWashEmaEvent()
}
