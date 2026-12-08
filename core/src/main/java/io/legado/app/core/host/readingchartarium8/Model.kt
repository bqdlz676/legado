package io.legado.app.core.host.readingchartarium8

/**
 * 笺册读数与闭区间命中只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheets 笺册读数，有效区间 [0, 40]，最近一次投递经钳制后的取值
 */
data class SheetBandRatioModel(
    val sheets: Int = 0,
)

/**
 * 笺册闭区间命中事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetBandRatioEvent.Reset，不带括号。
 */
sealed class SheetBandRatioEvent {

    /** 投递一个读数；越界钳到域内，钳制值不算命中。 */
    data class Push(val v: Int) : SheetBandRatioEvent()

    /** 回到全零初始态（两个计数与两个连续段一并清零）。 */
    object Reset : SheetBandRatioEvent()
}
