package io.legado.app.core.host.readingchartarium4

/**
 * 图表厅只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheets 册页张数，有效区间 [0, 42]
 * @param margin 边距档，有效区间 [0, 14]
 * @param seal 封印档，有效区间 [0, 6]
 * @param packed 叠册（sheets >= 34）latch 标记；一旦 true 不回落，Reset 才清零
 * @param wideMargin 宽边距（margin >= 10）标记；可随边距回落
 * @param sealed 封印（seal >= 4）标记；可随封印档回落
 */
data class SheetSealModel(
    val sheets: Int = 0,
    val margin: Int = 0,
    val seal: Int = 0,
    val packed: Boolean = false,
    val wideMargin: Boolean = false,
    val sealed: Boolean = false,
)

/**
 * 图表厅事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetSealEvent.Reset，不带括号。
 */
sealed class SheetSealEvent {

    /** 直接设定册页/边距/封印；任一入参 <0 拒绝。 */
    data class Stock(val sheets: Int, val margin: Int, val seal: Int) : SheetSealEvent()

    /** 册页增量；可为负，不拒绝，越界钳制。 */
    data class Add(val delta: Int) : SheetSealEvent()

    /** 边距增量；可为负，不拒绝，越界钳制。 */
    data class Inset(val delta: Int) : SheetSealEvent()

    /** 封印增量；可为负，不拒绝，越界钳制。 */
    data class Press(val delta: Int) : SheetSealEvent()

    /** 回到全零初始态（latch 与三个 flag 一并清零）。 */
    object Reset : SheetSealEvent()
}
