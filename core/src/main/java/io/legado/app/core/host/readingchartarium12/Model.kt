package io.legado.app.core.host.readingchartarium12

/**
 * 环形缓冲纸页只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律由 Host 就地推进环形缓冲；外部拿不到可变内部。
 *
 * @param sheets 纸页读数，有效区间 [0, 40]
 */
data class SheetRingModel(
    val sheets: Int = 0,
)

/**
 * 环形缓冲事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetRingEvent.Reset，不带括号。
 */
sealed class SheetRingEvent {

    /** 直接设定纸页读数；越界钳制到 [0,40]，用钳制后的值算样本毫秒。 */
    data class Fit(val sheets: Int) : SheetRingEvent()

    /** 纸页增量；可为负，不拒绝，越界钳制。 */
    data class Adjust(val delta: Int) : SheetRingEvent()

    /** 回到全零初始态：清空格子、游标归 0、环绕计数归零。 */
    object Reset : SheetRingEvent()
}
