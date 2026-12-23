package io.legado.app.core.host.readingpinax4

/**
 * 木牍条数与栏距只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核；本包与 core/host 其他子包互不 import。
 *
 * @property slips 牍条数，有效区间 [0, 36]
 * @property gap 栏距，有效区间 [0, 10]
 * @property tight 紧排标记（latch）：slips >= 30 一旦置真不回落
 * @property spaced 疏排标记：gap >= 7，可随栏距回落
 */
data class SlipModel(
    val slips: Int = 0,
    val gap: Int = 0,
    val tight: Boolean = false,
    val spaced: Boolean = false,
)

/**
 * 木牍事件族。
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipEvent.Reset，不带括号。
 */
sealed class SlipEvent {

    /** 直接设定牍条数与栏距。 */
    data class Cut(val slips: Int, val gap: Int) : SlipEvent()

    /** 牍条数增量：加到当前 slips 后按区间钳制，负增量合法。 */
    data class Insert(val delta: Int) : SlipEvent()

    /** 栏距增量：加到当前 gap 后按区间钳制，负增量合法。 */
    data class Widen(val delta: Int) : SlipEvent()

    /** 回到全零初始态。 */
    object Reset : SlipEvent()
}
