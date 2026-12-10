package io.legado.app.core.host.shelfabacus17

/**
 * 算珠双峰只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param bead 算珠读数，有效区间 [0, 24]
 */
data class BeadBimodalModel(
    val bead: Int = 0,
)

/**
 * 算珠双峰事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 BeadBimodalEvent.Reset，不带括号。
 */
sealed class BeadBimodalEvent {

    /** 投递一次算珠读数；越界钳到 [0, 24]，用钳后值算样本毫秒。 */
    data class Push(val bead: Int) : BeadBimodalEvent()

    /** 回到全零初始态（低/高两侧计数一并清零）。 */
    object Reset : BeadBimodalEvent()
}
