package io.legado.app.core.host.shelfabacus7

/**
 * 算板档位与珠数只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property rail 档位，有效区间 [0, 12]
 * @property bead 珠数，有效区间 [0, 20]
 * @property fullRail 满档标记，仅由 rail 决定：rail >= 10
 * @property heavyBead 重珠标记，仅由 bead 决定：bead >= 16
 */
data class RailModel(
    val rail: Int = 0,
    val bead: Int = 0,
    val fullRail: Boolean = false,
    val heavyBead: Boolean = false,
)

/**
 * 算板档位事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 RailEvent.Reset，不带括号。
 */
sealed class RailEvent {

    /** 直接设定档位与珠数。 */
    data class Set(val rail: Int, val bead: Int) : RailEvent()

    /** 珠数增量：加到当前 bead 后按区间钳制，负增量合法，不是拒绝。 */
    data class Slide(val delta: Int) : RailEvent()

    /** 档位增量：加到当前 rail 后按区间钳制，负增量合法，不是拒绝。 */
    data class Lift(val delta: Int) : RailEvent()

    /** 回到全零初始态。 */
    object Reset : RailEvent()
}
