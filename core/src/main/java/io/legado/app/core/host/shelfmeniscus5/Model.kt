package io.legado.app.core.host.shelfmeniscus5

/**
 * 液面跨距与拱起只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param span 跨距读数，有效区间 [0, 24]
 * @param rise 拱起读数，有效区间 [0, 16]
 * @param broad 宽面（span * rise >= 240）标记；可随字段回落
 * @param steep 陡拱（rise * 5 >= span * 3）标记；可随字段回落
 */
data class SpanRiseModel(
    val span: Int = 0,
    val rise: Int = 0,
    val broad: Boolean = false,
    val steep: Boolean = false,
)

/**
 * 液面跨距事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SpanRiseEvent.Reset，不带括号。
 */
sealed class SpanRiseEvent {

    /** 直接设定跨距/拱起；任一入参 <0 拒绝。 */
    data class Fit(val span: Int, val rise: Int) : SpanRiseEvent()

    /** 跨距增量；可为负，不拒绝，越界钳制。 */
    data class Widen(val delta: Int) : SpanRiseEvent()

    /** 拱起增量；可为负，不拒绝，越界钳制。 */
    data class Raise(val delta: Int) : SpanRiseEvent()

    /** 回到全零初始态（两个 flag 一并清零）。 */
    object Reset : SpanRiseEvent()
}
