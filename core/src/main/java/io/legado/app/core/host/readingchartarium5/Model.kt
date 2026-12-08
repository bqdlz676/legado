package io.legado.app.core.host.readingchartarium5

/**
 * 图表厅只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheets 图版读数，有效区间 [0, 40]
 * @param margin 边距读数，有效区间 [0, 12]
 * @param packed 满版（sheets >= 30）锁存标记；一旦置真不回落（latch）
 * @param dense 密排（sheets * margin >= 300）乘积标记；可随字段回落
 */
data class SheetDensityModel(
    val sheets: Int = 0,
    val margin: Int = 0,
    val packed: Boolean = false,
    val dense: Boolean = false,
)

/**
 * 图表厅事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetDensityEvent.Reset，不带括号。
 */
sealed class SheetDensityEvent {

    /** 直接设定图版/边距；任一入参 <0 拒绝。 */
    data class Stock(val sheets: Int, val margin: Int) : SheetDensityEvent()

    /** 图版增量；可为负，不拒绝，越界钳制。 */
    data class Add(val delta: Int) : SheetDensityEvent()

    /** 边距增量；可为负，不拒绝，越界钳制。 */
    data class Inset(val delta: Int) : SheetDensityEvent()

    /** 回到全零初始态（latch 与乘积 flag 一并清零）。 */
    object Reset : SheetDensityEvent()
}
