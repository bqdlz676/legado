package io.legado.app.core.host.readingpinax10

/**
 * 笺签累加器只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param slips 笺签读数，有效区间 [0, 36]
 * @param accMilli 积分器当前余额（结转后 0..9999）
 * @param spillCount 累计溢出结转次数（每扣减一次 10000 计一次）
 */
data class SlipAccumulateModel(
    val slips: Int = 0,
    val accMilli: Int = 0,
    val spillCount: Int = 0,
)

/**
 * 笺签累加事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipAccumulateEvent.Reset，不带括号。
 */
sealed class SlipAccumulateEvent {

    /** 推入一叠笺签读数；越界钳制到 [0,36] 并累计钳制次数。 */
    data class Push(val slips: Int) : SlipAccumulateEvent()

    /** 积分器回到全零初始态（acc 与 spillCount 一并清零）。 */
    object Reset : SlipAccumulateEvent()
}
