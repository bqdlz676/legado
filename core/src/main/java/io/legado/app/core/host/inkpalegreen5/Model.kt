package io.legado.app.core.host.inkpalegreen5

/**
 * 淡绿釉只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 粉坯读数，有效区间 [0.0, 9.0]
 * @param wash 釉水读数，有效区间 [0.0, 1.8]
 * @param matte 哑光（chalk >= 6.0）标记；可随 chalk 回落
 * @param rich 腴润（chalk * wash >= 4.5）乘积标记；可随字段回落
 */
data class ChalkWashModel(
    val chalk: Double = 0.0,
    val wash: Double = 0.0,
    val matte: Boolean = false,
    val rich: Boolean = false,
)

/**
 * 淡绿釉事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkWashEvent.Reset，不带括号。
 */
sealed class ChalkWashEvent {

    /** 直接设定粉坯/釉水；任一入参非有限值（NaN 或 ±Inf）拒绝。 */
    data class Mix(val chalk: Double, val wash: Double) : ChalkWashEvent()

    /** 粉坯增量；可为负，不拒绝，越界钳制。 */
    data class Add(val delta: Double) : ChalkWashEvent()

    /** 釉水增量；可为负，不拒绝，越界钳制。 */
    data class Thin(val delta: Double) : ChalkWashEvent()

    /** 回到全零初始态（两个 flag 一并清零）。 */
    object Reset : ChalkWashEvent()
}
