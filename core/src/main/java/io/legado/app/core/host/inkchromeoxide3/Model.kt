package io.legado.app.core.host.inkchromeoxide3

/**
 * 铬绿釉料只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property silica 硅料，有效区间 [0.0, 14.0]
 * @property flux 熔剂，有效区间 [0.0, 2.0]
 * @property glassy 玻化标记，仅由 silica 决定：silica >= 11.0
 * @property runny 流釉标记，仅由 flux 决定：flux >= 1.5
 */
data class ChromeoxideModel(
    val silica: Double = 0.0,
    val flux: Double = 0.0,
    val glassy: Boolean = false,
    val runny: Boolean = false,
)

/**
 * 铬绿釉料事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChromeoxideEvent.Reset，不带括号。
 */
sealed class ChromeoxideEvent {

    /** 直接设定硅料与熔剂。 */
    data class Batch(val silica: Double, val flux: Double) : ChromeoxideEvent()

    /** 硅料增量；delta 可为负（等价反向减量）。 */
    data class Stoke(val delta: Double) : ChromeoxideEvent()

    /** 熔剂增量；delta 可为负（等价反向减量）。 */
    data class Cut(val delta: Double) : ChromeoxideEvent()

    /** 回到全零初始态。 */
    object Reset : ChromeoxideEvent()
}
