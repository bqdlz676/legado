package io.legado.app.core.host.shelfmeniscus11

/**
 * 环形缓冲跨距只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律由 Host 就地推进环形缓冲；外部拿不到可变内部。
 *
 * @param span 跨距读数，有效区间 [0, 20]
 */
data class SpanRingModel(
    val span: Int = 0,
)

/**
 * 环形缓冲事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SpanRingEvent.Reset，不带括号。
 */
sealed class SpanRingEvent {

    /** 直接设定跨距；越界钳制到 [0,20]，用钳制后的值算样本毫秒。 */
    data class Fit(val span: Int) : SpanRingEvent()

    /** 跨距增量；可为负，不拒绝，越界钳制。 */
    data class Adjust(val delta: Int) : SpanRingEvent()

    /** 回到全零初始态：清空格子、游标归 0、环绕计数归零。 */
    object Reset : SpanRingEvent()
}
