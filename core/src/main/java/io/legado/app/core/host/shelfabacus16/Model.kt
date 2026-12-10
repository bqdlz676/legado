package io.legado.app.core.host.shelfabacus16

/**
 * 算珠抖动度只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param bead 算珠读数，有效区间 [0, 24]（越界已钳制）
 * @param sampleMilli 本次样本毫秒值，round(10000.0 * bead / 24.0)
 * @param deltaMilli 本次样本与上一样本的绝对差；首样本为 0
 * @param scoreMilli 抖动度：最近最多 3 条 |delta| 之和整除条数
 * @param windowCount 当前窗口内 |delta| 条数（1..3）
 */
data class BeadJitterModel(
    val bead: Int = 0,
    val sampleMilli: Int = 0,
    val deltaMilli: Int = 0,
    val scoreMilli: Int = 0,
    val windowCount: Int = 0,
)

/**
 * 算珠抖动事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 BeadJitterEvent.Reset，不带括号。
 */
sealed class BeadJitterEvent {

    /** 推入一个算珠读数；越界钳到 [0, 24]，不拒绝。 */
    data class Push(val bead: Int) : BeadJitterEvent()

    /** 回到全零初始态：上一样本与抖动窗口一并清空。 */
    object Reset : BeadJitterEvent()
}
