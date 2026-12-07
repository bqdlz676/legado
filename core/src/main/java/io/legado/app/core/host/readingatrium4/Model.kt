package io.legado.app.core.host.readingatrium4

/**
 * 中庭开间只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property bays 开间跨数，有效区间 [0, 16]
 * @property voidSpan 净跨，有效区间 [0, 8]
 * @property grand 宏敞标记，latch：一旦 true 不回落（Reset 除外），判定 bays >= 12
 * @property airy 通透标记，可回落，判定 voidSpan >= 6
 */
data class AtriumModel(
    val bays: Int = 0,
    val voidSpan: Int = 0,
    val grand: Boolean = false,
    val airy: Boolean = false,
)

/**
 * 中庭事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 AtriumEvent.Reset，不带括号。
 */
sealed class AtriumEvent {

    /** 直接设定开间跨数与净跨。 */
    data class Frame(val bays: Int, val voidSpan: Int) : AtriumEvent()

    /** 开间跨数增量；delta 可为负（等价收进）。 */
    data class Add(val delta: Int) : AtriumEvent()

    /** 净跨增量；delta 可为负（等价收分）。 */
    data class Breathe(val delta: Int) : AtriumEvent()

    /** 回到全零初始态。 */
    object Reset : AtriumEvent()
}
