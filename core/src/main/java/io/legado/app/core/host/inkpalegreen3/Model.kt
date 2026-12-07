package io.legado.app.core.host.inkpalegreen3

/**
 * 淡绿釉只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移产出新实例；Double 字段 Empty 为 0.0。
 *
 * @param chalk 釉料含量，有效区间 [0.0, 12.0]
 * @param wash 薄釉度，有效区间 [0.0, 1.5]
 * @param matte 亚光（chalk >= 9.0）标记
 * @param fluid 流釉（wash >= 1.0）标记
 */
data class ChalkModel(
    val chalk: Double = 0.0,
    val wash: Double = 0.0,
    val matte: Boolean = false,
    val fluid: Boolean = false,
)

/**
 * 淡绿釉事件族。
 *
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkEvent.Reset，不带括号。
 */
sealed class ChalkEvent {

    /** 直接设定釉料含量与薄釉度；任一 Double 非有限值拒绝。 */
    data class Blend(val chalk: Double, val wash: Double) : ChalkEvent()

    /** 釉料含量增量；可为负，不拒绝，越界钳制。 */
    data class Add(val delta: Double) : ChalkEvent()

    /** 薄釉度增量；可为负，不拒绝，越界钳制。 */
    data class Thin(val delta: Double) : ChalkEvent()

    /** 回到全零初始态。 */
    object Reset : ChalkEvent()
}
