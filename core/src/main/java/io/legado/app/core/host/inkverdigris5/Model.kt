package io.legado.app.core.host.inkverdigris5

/**
 * 铜绿釉只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property patina 铜绿厚度，有效区间 [0.0, 6.0]
 * @property acid 酸度，有效区间 [0.0, 3.0]
 * @property crusted 结壳标记，仅由 patina 决定：patina >= 4.5
 * @property etched 蚀刻标记，仅由 acid 决定：acid >= 2.0
 */
data class VerdigrisModel(
    val patina: Double = 0.0,
    val acid: Double = 0.0,
    val crusted: Boolean = false,
    val etched: Boolean = false,
)

/**
 * 铜绿釉事件族。
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 VerdigrisEvent.Reset，不带括号。
 */
sealed class VerdigrisEvent {

    /** 直接设定铜绿厚度与酸度。 */
    data class Coat(val patina: Double, val acid: Double) : VerdigrisEvent()

    /** 铜绿增量；delta 可为负（等价反向减薄）。 */
    data class Drip(val delta: Double) : VerdigrisEvent()

    /** 酸度增量；delta 可为负（等价反向中和）。 */
    data class Wash(val delta: Double) : VerdigrisEvent()

    /** 回到全零初始态。 */
    object Reset : VerdigrisEvent()
}
