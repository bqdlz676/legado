package io.legado.app.core.host.readingchartarium10

/**
 * 双通道仲裁只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param low 左通道候选读数，有效区间 [0, 40]
 * @param high 右通道候选读数，有效区间 [0, 40]
 * @param winnerChannel 胜方通道；-1 表示尚无胜者
 * @param switchCount 胜方通道相对上一次发生切换的累计次数（首次投递不计）
 * @param scoreMilli 胜方折算值（0..10000），等于胜方通道的折算读数
 */
data class SheetArbitrationModel(
    val low: Int = 0,
    val high: Int = 0,
    val winnerChannel: Int = -1,
    val switchCount: Int = 0,
    val scoreMilli: Int = 0,
)

/**
 * 双通道仲裁事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetArbitrationEvent.Reset，不带括号。
 */
sealed class SheetArbitrationEvent {

    /** 投递一对候选值；越界先钳制到域内，再按系数折算。 */
    data class Push(val low: Int, val high: Int) : SheetArbitrationEvent()

    /** 清空胜者通道与切换计数，回到全零初始态。 */
    object Reset : SheetArbitrationEvent()
}
