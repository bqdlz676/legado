package io.legado.app.core.host.shelfmeniscus15

/**
 * 快慢双窗采样只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param span 跨距读数，有效区间 [0, 20]
 * @param sampleMilli 本次样本毫秒，= span * 500（越界先钳到域内再算）
 * @param fastMilli 快窗均值，最近 2 条样本毫秒之和整除条数；不足按实际条数
 * @param slowMilli 慢窗均值，窗口全部样本（至多 4 条）之和整除条数
 * @param windowCount 当前窗口内样本条数，0..4
 * @param scoreMilli 快慢差评分，clamp(5000 + fastMilli - slowMilli, 0, 10000)
 */
data class SpanDualWindowModel(
    val span: Int = 0,
    val sampleMilli: Int = 0,
    val fastMilli: Int = 0,
    val slowMilli: Int = 0,
    val windowCount: Int = 0,
    val scoreMilli: Int = 5000,
)

/**
 * 快慢双窗事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SpanDualWindowEvent.Reset，不带括号。
 */
sealed class SpanDualWindowEvent {

    /** 推入一个跨距样本；可为负，不拒绝，越界钳到 [0,20]。 */
    data class Sample(val span: Int) : SpanDualWindowEvent()

    /** 清空窗口并回到全零初始态。 */
    object Reset : SpanDualWindowEvent()
}
