package io.legado.app.core.host.shelfmeniscus12

/**
 * 跨距饱和只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param span 跨距读数，有效区间 [0, 20]
 */
data class SpanSaturationModel(
    val span: Int = 0,
)

/**
 * 跨距饱和事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SpanSaturationEvent.Reset，不带括号。
 */
sealed class SpanSaturationEvent {

    /** 直接设定跨距；越界钳到区间内，用钳后值算样本。 */
    data class Fit(val span: Int) : SpanSaturationEvent()

    /** 跨距增量；可为负，不拒绝，越界钳制。 */
    data class Shift(val delta: Int) : SpanSaturationEvent()

    /** 回到全零初始态（饱和计数与得分一并清零）。 */
    object Reset : SpanSaturationEvent()
}
