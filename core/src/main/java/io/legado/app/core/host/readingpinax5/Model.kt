package io.legado.app.core.host.readingpinax5

/**
 * 木牍条数与栏距只读状态。
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型；本包与 core/host 其他子包互不 import。
 *
 * @property slips 牍条数，有效区间 [0, 32]
 * @property gap 栏距，有效区间 [0, 8]
 * @property tight 紧排标记（latch）：slips >= 26，一旦置真不回落
 * @property spaced 疏排标记：gap >= 6，可随栏距回落
 * @property even 匀整组合标记：slips >= 16 且 gap <= 2（两字段共同决定，非 latch）
 */
data class SlipGapModel(
    val slips: Int = 0,
    val gap: Int = 0,
    val tight: Boolean = false,
    val spaced: Boolean = false,
    val even: Boolean = false,
)

/**
 * 木牍条数与栏距事件族。
 * 为什么 sealed：事件类型编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipGapEvent.Reset，不带括号。
 */
sealed class SlipGapEvent {

    /** 直接设定牍条数与栏距。 */
    data class Cut(val slips: Int, val gap: Int) : SlipGapEvent()

    /** 牍条数增量：加到当前 slips 后按区间钳制，负增量合法。 */
    data class Insert(val delta: Int) : SlipGapEvent()

    /** 栏距增量：加到当前 gap 后按区间钳制，负增量合法。 */
    data class Widen(val delta: Int) : SlipGapEvent()

    /** 回到全零初始态。 */
    object Reset : SlipGapEvent()
}
