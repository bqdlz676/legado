package io.legado.app.core.host.inkpalegreen4

/**
 * 淡绿釉只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 白垩分量，有效区间 [0.0, 10.0]
 * @param wash 水洗分量，有效区间 [0.0, 2.0]
 * @param tint 罩色分量，有效区间 [0.0, 1.0]
 * @param matte 哑光（chalk >= 7.5）标记；可随 chalk 回落
 * @param fluid 流釉（wash >= 1.5）标记；可随 wash 回落
 * @param tinted 罩色（tint >= 0.6）标记；可随 tint 回落
 */
data class ChalkTintModel(
    val chalk: Double = 0.0,
    val wash: Double = 0.0,
    val tint: Double = 0.0,
    val matte: Boolean = false,
    val fluid: Boolean = false,
    val tinted: Boolean = false,
)

/**
 * 淡绿釉事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkTintEvent.Reset，不带括号。
 */
sealed class ChalkTintEvent {

    /** 直接设定白垩/水洗/罩色；任一入参非有限值（NaN/±Inf）拒绝。 */
    data class Blend(val chalk: Double, val wash: Double, val tint: Double) : ChalkTintEvent()

    /** 白垩增量；可为负，不拒绝，越界钳制；非有限值拒绝。 */
    data class Add(val delta: Double) : ChalkTintEvent()

    /** 水洗增量；可为负，不拒绝，越界钳制；非有限值拒绝。 */
    data class Thin(val delta: Double) : ChalkTintEvent()

    /** 罩色增量；可为负，不拒绝，越界钳制；非有限值拒绝。 */
    data class Tone(val delta: Double) : ChalkTintEvent()

    /** 回到全零初始态（三个 flag 一并清零）。 */
    object Reset : ChalkTintEvent()
}
