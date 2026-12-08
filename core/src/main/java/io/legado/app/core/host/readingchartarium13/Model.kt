package io.legado.app.core.host.readingchartarium13

/**
 * 图册饱和只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheets 图册读数，有效区间 [0, 40]
 */
data class SheetSaturationModel(
    val sheets: Int = 0,
)

/**
 * 图册饱和事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetSaturationEvent.Reset，不带括号。
 */
sealed class SheetSaturationEvent {

    /** 直接设定图册量；越界钳到区间内，用钳后值算样本。 */
    data class Fit(val sheets: Int) : SheetSaturationEvent()

    /** 图册量增量；可为负，不拒绝，越界钳制。 */
    data class Shift(val delta: Int) : SheetSaturationEvent()

    /** 回到全零初始态（饱和计数与得分一并清零）。 */
    object Reset : SheetSaturationEvent()
}
