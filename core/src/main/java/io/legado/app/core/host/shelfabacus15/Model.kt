package io.legado.app.core.host.shelfabacus15

/**
 * 算珠门限采样保持只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param bead 算珠读数，有效区间 [0, 24]
 * @param sampleMilli 最近一次推送计算出的采样毫秒
 * @param heldMilli 当前被保持的基准毫秒；空态为 0
 */
data class BeadHoldModel(
    val bead: Int = 0,
    val sampleMilli: Int = 0,
    val heldMilli: Int = 0,
)

/**
 * 算珠采样事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 BeadHoldEvent.Reset，不带括号。
 */
sealed class BeadHoldEvent {

    /** 推送一个算珠读数；越界钳制到域内，用钳后值算采样。 */
    data class Push(val bead: Int) : BeadHoldEvent()

    /** 清空 held 与接受/保持两个计数，回到初始态。 */
    object Reset : BeadHoldEvent()
}
