package io.legado.app.core.host.shelfabacus9

/**
 * 算筹轨距与珠位只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param rail 轨距读数，有效区间 [0, 16]
 * @param bead 珠位读数，有效区间 [0, 24]
 */
data class PieceRailModel(
    val rail: Int = 0,
    val bead: Int = 0,
)

/**
 * 算筹轨距事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 PieceRailEvent.Reset，不带括号。
 */
sealed class PieceRailEvent {

    /** 直接设定轨距/珠位；越界一律钳制到区间内，不抛异常。 */
    data class Fit(val rail: Int, val bead: Int) : PieceRailEvent()

    /** 轨距增量；可为负，不拒绝，越界钳制。 */
    data class ShiftRail(val delta: Int) : PieceRailEvent()

    /** 珠位增量；可为负，不拒绝，越界钳制。 */
    data class ShiftBead(val delta: Int) : PieceRailEvent()

    /** 回到全零初始态。 */
    object Reset : PieceRailEvent()
}
