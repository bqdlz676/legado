package io.legado.app.core.host.shelfmeniscus3

/**
 * 弯月面液面边缘只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param rim 液面边缘高度，有效区间 [0, 200]
 * @param bow 弯度，有效区间 [0, 64]
 * @param sharp 边缘锐利（rim >= 150）标记
 * @param bowed 弯度成型（bow >= 48）标记
 */
data class RimModel(
    val rim: Int = 0,
    val bow: Int = 0,
    val sharp: Boolean = false,
    val bowed: Boolean = false,
)

/**
 * 液面弯度事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 RimEvent.Reset，不带括号。
 */
sealed class RimEvent {

    /** 直接设定边缘高度与弯度；任一入参 <0 拒绝。 */
    data class Seat(val rim: Int, val bow: Int) : RimEvent()

    /** 边缘高度增量；可为负，不拒绝，越界钳制到区间。 */
    data class File(val delta: Int) : RimEvent()

    /** 弯度增量；可为负，不拒绝，越界钳制到区间。 */
    data class Depress(val delta: Int) : RimEvent()

    /** 回到全零初始态。 */
    object Reset : RimEvent()
}
