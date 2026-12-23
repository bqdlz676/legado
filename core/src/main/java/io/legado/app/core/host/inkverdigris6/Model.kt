package io.legado.app.core.host.inkverdigris6

/**
 * 铜绿沉积只读状态。
 * 为什么全 val：Model 不可变，迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property coat 沉积厚度，有效区间 [0.0, 7.0]
 * @property damp 湿度，有效区间 [0.0, 2.5]
 * @property crusted 结壳标记，仅由 coat 决定：coat >= 5.25
 * @property humid 潮湿标记，仅由 damp 决定：damp >= 1.75
 */
data class VerdigrisCoatModel(
    val coat: Double = 0.0,
    val damp: Double = 0.0,
    val crusted: Boolean = false,
    val humid: Boolean = false,
)

/**
 * 铜绿沉积事件族。
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 CoatEvent.Reset，不带括号。
 */
sealed class CoatEvent {

    /** 直接设定沉积厚度与湿度。 */
    data class Spread(val coat: Double, val damp: Double) : CoatEvent()

    /** 沉积厚度增量；delta 可为负（等价反向剥离）。 */
    data class Layer(val delta: Double) : CoatEvent()

    /** 湿度增量；delta 可为负（等价反向风干）。 */
    data class Dry(val delta: Double) : CoatEvent()

    /** 回到全零初始态。 */
    object Reset : CoatEvent()
}
