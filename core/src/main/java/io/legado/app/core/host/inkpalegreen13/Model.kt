package io.legado.app.core.host.inkpalegreen13

/**
 * 粉笔饱和只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 粉笔读数，有效区间 [0, 10]
 */
data class ChalkSaturationModel(
    val chalk: Int = 0,
)

/**
 * 粉笔饱和事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkSaturationEvent.Reset，不带括号。
 */
sealed class ChalkSaturationEvent {

    /** 直接设定粉笔量；越界钳到区间内，用钳后值算样本。 */
    data class Fit(val chalk: Int) : ChalkSaturationEvent()

    /** 粉笔量增量；可为负，不拒绝，越界钳制。 */
    data class Shift(val delta: Int) : ChalkSaturationEvent()

    /** 回到全零初始态（饱和计数与得分一并清零）。 */
    object Reset : ChalkSaturationEvent()
}
