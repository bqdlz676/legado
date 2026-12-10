package io.legado.app.core.host.shelfabacus11

/**
 * 算珠抬升只读状态（整数 EMA N=4 + 趋势）。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param bead 算珠读数，有效区间 [0, 24]
 * @param lift 抬升读数，有效区间 [0, 16]
 * @param emaMilli 样本毫秒数的整数指数滑动平均（N=4，旧值权重 3/4、新样本权重 1/4）
 * @param trend 相对上一次样本的趋势：升 1、降 -1、持平 0；首样本 0
 */
data class BeadLiftEmaModel(
    val bead: Int = 0,
    val lift: Int = 0,
    val emaMilli: Int = 0,
    val trend: Int = 0,
)

/**
 * 算珠抬升事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 BeadLiftEmaEvent.Reset，不带括号。
 */
sealed class BeadLiftEmaEvent {

    /** 直接设定算珠/抬升；越界钳制到域内，不拒绝、不抛异常。 */
    data class Fit(val bead: Int, val lift: Int) : BeadLiftEmaEvent()

    /** 算珠增量；可为负，不拒绝，越界钳制。 */
    data class Widen(val delta: Int) : BeadLiftEmaEvent()

    /** 抬升增量；可为负，不拒绝，越界钳制。 */
    data class Raise(val delta: Int) : BeadLiftEmaEvent()

    /** 回到全零初始态（ema、prevSample、trend 一并清空）。 */
    object Reset : BeadLiftEmaEvent()
}
