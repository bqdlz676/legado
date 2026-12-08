package io.legado.app.core.host.readingpinax12

/**
 * 签条滑移抖动度只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param slips 滑移签条读数，有效区间 [0, 36]（越界已钳制）
 * @param sampleMilli 本次样本毫秒值，round(10000.0 * slips / 36.0)
 * @param deltaMilli 本次样本与上一样本的绝对差；首样本为 0
 * @param scoreMilli 抖动度：最近最多 3 条 |delta| 之和整除条数
 * @param windowCount 当前窗口内 |delta| 条数（1..3）
 */
data class SlipJitterModel(
    val slips: Int = 0,
    val sampleMilli: Int = 0,
    val deltaMilli: Int = 0,
    val scoreMilli: Int = 0,
    val windowCount: Int = 0,
)

/**
 * 签条滑移抖动事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipJitterEvent.Reset，不带括号。
 */
sealed class SlipJitterEvent {

    /** 推入一个滑移读数；越界钳到 [0, 36]，不拒绝。 */
    data class Push(val slips: Int) : SlipJitterEvent()

    /** 回到全零初始态：上一样本与抖动窗口一并清空。 */
    object Reset : SlipJitterEvent()
}
