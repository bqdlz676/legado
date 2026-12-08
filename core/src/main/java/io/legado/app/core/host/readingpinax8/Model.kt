package io.legado.app.core.host.readingpinax8

/**
 * 滑距束带只读状态（整数 EMA N=4 + 趋势）。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param slips 滑距读数，有效区间 [0, 36]
 * @param band 束带读数，有效区间 [0, 8]
 * @param emaMilli 样本毫秒数的整数指数滑动平均（N=4，旧值权重 3/4、新样本权重 1/4）
 * @param trend 相对上一次样本的趋势：升 1、降 -1、持平 0；首样本 0
 */
data class SlipBandEmaModel(
    val slips: Int = 0,
    val band: Int = 0,
    val emaMilli: Int = 0,
    val trend: Int = 0,
)

/**
 * 滑距束带事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipBandEmaEvent.Reset，不带括号。
 */
sealed class SlipBandEmaEvent {

    /** 直接设定滑距/束带；越界钳制到域内，不拒绝、不抛异常。 */
    data class Fit(val slips: Int, val band: Int) : SlipBandEmaEvent()

    /** 滑距增量；可为负，不拒绝，越界钳制。 */
    data class Widen(val delta: Int) : SlipBandEmaEvent()

    /** 束带增量；可为负，不拒绝，越界钳制。 */
    data class Raise(val delta: Int) : SlipBandEmaEvent()

    /** 回到全零初始态（ema、prevSample、trend 一并清空）。 */
    object Reset : SlipBandEmaEvent()
}
