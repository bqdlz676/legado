package io.legado.app.core.host.shelfabacus19

/**
 * 算珠滑轨与算珠只读状态。
 *
 * 为什么全 val：Model 不可变，每次 Push 都产出新实例，外部拿不到可变内部。
 *
 * @param rail 滑轨读数，有效区间 [0, 16]
 * @param bead 算珠读数，有效区间 [0, 24]
 * @param railClamped 最近一次 Push 中 rail 被钳到域内的标记
 * @param beadClamped 最近一次 Push 中 bead 被钳到域内的标记
 */
data class RailBeadProductModel(
    val rail: Int = 0,
    val bead: Int = 0,
    val railClamped: Boolean = false,
    val beadClamped: Boolean = false,
)

/**
 * 算珠乘积事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 RailBeadProductEvent.Reset，不带括号。
 */
sealed class RailBeadProductEvent {

    /** 同时投递滑轨/算珠两个读数；越界各自钳制到域内。 */
    data class Push(val rail: Int, val bead: Int) : RailBeadProductEvent()

    /** 回到全零初始态（计数与最近值一并清零）。 */
    object Reset : RailBeadProductEvent()
}
