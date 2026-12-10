package io.legado.app.core.host.readingatrium5

/**
 * 中庭柱网只读状态。
 * 为什么全 val：Model 不可变，迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property columns 柱列数，有效区间 [0, 20]
 * @property span 开间跨度，有效区间 [0, 12]
 * @property hall 通高厅堂标记（latch）：columns >= 15，一旦置真不回落
 * @property airy 通透标记：span >= 9，可回落
 */
data class ColumnModel(
    val columns: Int = 0,
    val span: Int = 0,
    val hall: Boolean = false,
    val airy: Boolean = false,
)

/**
 * 中庭柱网事件族。
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ColumnEvent.Reset，不带括号。
 */
sealed class ColumnEvent {

    /** 直接设定柱列数与开间跨度。 */
    data class Plan(val columns: Int, val span: Int) : ColumnEvent()

    /** 柱列数增量；delta 可为负（等价反向撤柱）。 */
    data class Raise(val delta: Int) : ColumnEvent()

    /** 开间跨度增量；delta 可为负（等价反向收窄）。 */
    data class Widen(val delta: Int) : ColumnEvent()

    /** 回到全零初始态（latch 一并清零）。 */
    object Reset : ColumnEvent()
}
