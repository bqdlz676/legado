package io.legado.app.core.host.shelfmeniscus7

/**
 * 跨距桶直方图只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param span 最近一次跨距读数，有效区间 [0, 20]
 */
data class SpanBucketHistogramModel(
    val span: Int = 0,
)

/**
 * 跨距桶直方图事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SpanBucketHistogramEvent.Reset，不带括号。
 */
sealed class SpanBucketHistogramEvent {

    /** 投递一个跨距读数；越界钳到域内并计入钳制计数，原始越界值不落桶。 */
    data class Push(val span: Int) : SpanBucketHistogramEvent()

    /** 清空全部桶计数与总数；桶计数归零，众数与得分回到全空口径。 */
    object Reset : SpanBucketHistogramEvent()
}
