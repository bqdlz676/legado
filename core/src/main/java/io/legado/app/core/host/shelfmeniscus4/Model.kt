package io.legado.app.core.host.shelfmeniscus4

/**
 * 液面边缘只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param rim 缘口读数，有效区间 [0, 160]
 * @param bow 弯度读数，有效区间 [0, 48]
 * @param lip 唇口读数，有效区间 [0, 8]
 * @param sharp 锐缘（rim >= 120）标记；可随 rim 回落
 * @param bowed 弯唇（bow >= 36）标记；可随 bow 回落
 * @param lipped 翻唇（lip >= 6）标记；可随 lip 回落
 */
data class RimEdgeModel(
    val rim: Int = 0,
    val bow: Int = 0,
    val lip: Int = 0,
    val sharp: Boolean = false,
    val bowed: Boolean = false,
    val lipped: Boolean = false,
)

/**
 * 液面边缘事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 RimEdgeEvent.Reset，不带括号。
 */
sealed class RimEdgeEvent {

    /** 直接设定缘/弯/唇；任一入参 <0 拒绝。 */
    data class Seat(val rim: Int, val bow: Int, val lip: Int) : RimEdgeEvent()

    /** 缘口增量；可为负，不拒绝，越界钳制。 */
    data class File(val delta: Int) : RimEdgeEvent()

    /** 弯度增量；可为负，不拒绝，越界钳制。 */
    data class Depress(val delta: Int) : RimEdgeEvent()

    /** 唇口增量；可为负，不拒绝，越界钳制。 */
    data class Lip(val delta: Int) : RimEdgeEvent()

    /** 回到全零初始态（三个 flag 一并清零）。 */
    object Reset : RimEdgeEvent()
}
