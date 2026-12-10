package io.legado.app.core.host.shelfmeniscus16

/**
 * 液面跨距饱和曲线只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param span 跨距读数，有效区间 [0, 20]
 */
data class SpanSaturateCurveModel(
    val span: Int = 0,
)

/**
 * 液面跨距饱和曲线事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SpanSaturateCurveEvent.Reset，不带括号。
 */
sealed class SpanSaturateCurveEvent {

    /** 直接设定跨距；越界钳到域内。 */
    data class Push(val span: Int) : SpanSaturateCurveEvent()

    /** 回到全零初始态（计数一并清零）。 */
    object Reset : SpanSaturateCurveEvent()
}
