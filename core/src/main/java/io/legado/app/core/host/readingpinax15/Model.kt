package io.legado.app.core.host.readingpinax15

/**
 * 笺页叠数与缝隙只读状态。
 *
 * 为什么全 val：Model 不可变，每次 Push 都产出新实例，外部拿不到可变内部。
 *
 * @param slips 叠页读数，有效区间 [0, 36]
 * @param gap 缝隙读数，有效区间 [0, 10]
 * @param slipsClamped 最近一次 Push 中 slips 被钳到域内的标记
 * @param gapClamped 最近一次 Push 中 gap 被钳到域内的标记
 */
data class SlipGapProductModel(
    val slips: Int = 0,
    val gap: Int = 0,
    val slipsClamped: Boolean = false,
    val gapClamped: Boolean = false,
)

/**
 * 笺缝乘积事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipGapProductEvent.Reset，不带括号。
 */
sealed class SlipGapProductEvent {

    /** 同时投递叠页/缝隙两个读数；越界各自钳制到域内。 */
    data class Push(val slips: Int, val gap: Int) : SlipGapProductEvent()

    /** 回到全零初始态（计数与最近值一并清零）。 */
    object Reset : SlipGapProductEvent()
}
