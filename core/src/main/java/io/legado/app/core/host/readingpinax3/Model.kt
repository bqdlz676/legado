package io.legado.app.core.host.readingpinax3

/**
 * 木牍栏距只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property rows 栏数，有效区间 [0, 40]
 * @property gutter 栏距，有效区间 [0, 12]
 * @property crowded 拥挤 latch：一旦 true 不回落（仅 Reset 清零）
 * @property loose 疏朗标记，可回落
 */
data class PinaxModel(
    val rows: Int = 0,
    val gutter: Int = 0,
    val crowded: Boolean = false,
    val loose: Boolean = false,
)

/**
 * 木牍栏距事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 PinaxEvent.Reset，不带括号。
 */
sealed class PinaxEvent {

    /** 直接设定栏数与栏距。 */
    data class Rule(val rows: Int, val gutter: Int) : PinaxEvent()

    /** 栏数增量；delta 可为负（等价反向减量）。 */
    data class Add(val delta: Int) : PinaxEvent()

    /** 栏距增量；delta 可为负（等价反向减量）。 */
    data class Spread(val delta: Int) : PinaxEvent()

    /** 回到全零初始态。 */
    object Reset : PinaxEvent()
}
