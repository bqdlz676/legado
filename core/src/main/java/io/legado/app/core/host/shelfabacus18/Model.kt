package io.legado.app.core.host.shelfabacus18

/**
 * 算珠单调段只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param lastValue 最近一次入窗的算珠值（钳制后），有效区间 [0, 24]
 * @param runLen 当前窗口内最长严格递增连续段长度（至少 1）
 * @param windowCount 当前窗口样本数（上限 5）
 * @param scoreMilli 单调段得分 = runLen * 2000（毫秒口径）
 */
data class BeadMonotonicModel(
    val lastValue: Int = 0,
    val runLen: Int = 1,
    val windowCount: Int = 0,
    val scoreMilli: Int = 2000,
)

/**
 * 算珠单调段事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 BeadMonotonicEvent.Reset，不带括号。
 */
sealed class BeadMonotonicEvent {

    /** 推入一个算珠读数；越界钳到 [0, 24]，用钳制后的值入窗。 */
    data class Push(val bead: Int) : BeadMonotonicEvent()

    /** 清空窗口，回到初始态。 */
    object Reset : BeadMonotonicEvent()
}
