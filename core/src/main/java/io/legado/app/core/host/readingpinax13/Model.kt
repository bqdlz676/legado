package io.legado.app.core.host.readingpinax13

/**
 * 签牌双峰只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param slips 签牌读数，有效区间 [0, 36]
 */
data class SlipBimodalModel(
    val slips: Int = 0,
)

/**
 * 签牌双峰事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SlipBimodalEvent.Reset，不带括号。
 */
sealed class SlipBimodalEvent {

    /** 投递一次签牌读数；越界钳到 [0, 36]，用钳后值算样本毫秒。 */
    data class Push(val slips: Int) : SlipBimodalEvent()

    /** 回到全零初始态（低/高两侧计数一并清零）。 */
    object Reset : SlipBimodalEvent()
}
