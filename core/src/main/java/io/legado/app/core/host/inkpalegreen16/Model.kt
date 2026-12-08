package io.legado.app.core.host.inkpalegreen16

/**
 * 淡青粉笔饱和曲线只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 粉笔读数，有效区间 [0, 9]
 */
data class ChalkSaturateCurveModel(
    val chalk: Int = 0,
)

/**
 * 淡青粉笔饱和曲线事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkSaturateCurveEvent.Reset，不带括号。
 */
sealed class ChalkSaturateCurveEvent {

    /** 直接设定粉笔读数；越界钳到域内。 */
    data class Push(val chalk: Int) : ChalkSaturateCurveEvent()

    /** 回到全零初始态（计数一并清零）。 */
    object Reset : ChalkSaturateCurveEvent()
}
