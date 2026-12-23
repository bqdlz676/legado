package io.legado.app.core.host.readingchartarium3

/**
 * 图表厅只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheet 图板张数，有效区间 [0, 48]
 * @param margin 边距档，有效区间 [0, 16]
 * @param packed 图板叠满（sheet >= 40）latch 标记；一旦 true 不回落，Reset 才清零
 * @param wideMargin 宽边距（margin >= 12）标记；可随边距回落
 */
data class SheetModel(
    val sheet: Int = 0,
    val margin: Int = 0,
    val packed: Boolean = false,
    val wideMargin: Boolean = false,
)

/**
 * 图表厅事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetEvent.Reset，不带括号。
 */
sealed class SheetEvent {

    /** 直接设定图板张数与边距；任一入参 <0 拒绝。 */
    data class Stock(val sheet: Int, val margin: Int) : SheetEvent()

    /** 图板张数增量；可为负，不拒绝，越界钳制。 */
    data class Add(val delta: Int) : SheetEvent()

    /** 边距档增量；可为负，不拒绝，越界钳制。 */
    data class Inset(val delta: Int) : SheetEvent()

    /** 回到全零初始态（latch 一并清零）。 */
    object Reset : SheetEvent()
}
