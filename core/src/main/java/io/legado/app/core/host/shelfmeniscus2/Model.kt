package io.legado.app.core.host.shelfmeniscus2

/**
 * 弯月面液位校准只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param edge 边沿高度，有效区间 [0, 240]
 * @param depth 浸入深度，有效区间 [0, 96]
 * @param ragged 边沿超阈值（edge > 180）标记
 * @param brimming 液位满溢（depth >= 80）标记
 */
data class MeniscusModel(
    val edge: Int = 0,
    val depth: Int = 0,
    val ragged: Boolean = false,
    val brimming: Boolean = false,
)

/**
 * 弯月面校准事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 MeniscusEvent.Reset，不带括号。
 */
sealed class MeniscusEvent {

    /** 直接设定边沿与深度。 */
    data class Adjust(val edge: Int, val depth: Int) : MeniscusEvent()

    /** 深度只增；delta 为增量。 */
    data class Raise(val delta: Int) : MeniscusEvent()

    /** 深度只减；delta 为正数语义的减量。 */
    data class Trim(val delta: Int) : MeniscusEvent()

    /** 回到全零初始态。 */
    object Reset : MeniscusEvent()
}
