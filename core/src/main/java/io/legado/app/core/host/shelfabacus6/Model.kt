package io.legado.app.core.host.shelfabacus6

/**
 * 算板珠列布局只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property row 珠行，有效区间 [0, 9]
 * @property cols 珠列，有效区间 [0, 24]
 * @property dense 密列标记，仅由 cols 决定：cols >= 18
 * @property tall 高行标记，仅由 row 决定：row >= 7
 */
data class BeadModel(
    val row: Int = 0,
    val cols: Int = 0,
    val dense: Boolean = false,
    val tall: Boolean = false,
)

/**
 * 算板珠列事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 BeadEvent.Reset，不带括号。
 */
sealed class BeadEvent {

    /** 直接设定珠行与珠列。 */
    data class Arrange(val row: Int, val cols: Int) : BeadEvent()

    /** 珠列只增；rightDelta 为正向增量。 */
    data class Push(val rightDelta: Int) : BeadEvent()

    /** 珠列只减；leftDelta 为正数语义的减量。 */
    data class Pull(val leftDelta: Int) : BeadEvent()

    /** 回到全零初始态。 */
    object Reset : BeadEvent()
}
