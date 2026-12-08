package io.legado.app.core.host.inkpalegreen7

/**
 * 粉笔色桶直方图只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 最近一次粉笔色读数，有效区间 [0, 9]
 */
data class ChalkBucketHistogramModel(
    val chalk: Int = 0,
)

/**
 * 粉笔色桶直方图事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkBucketHistogramEvent.Reset，不带括号。
 */
sealed class ChalkBucketHistogramEvent {

    /** 投递一个粉笔色读数；越界钳到域内并计入钳制计数，原始越界值不落桶。 */
    data class Push(val chalk: Int) : ChalkBucketHistogramEvent()

    /** 清空全部桶计数与总数；桶计数归零，众数与得分回到全空口径。 */
    object Reset : ChalkBucketHistogramEvent()
}
