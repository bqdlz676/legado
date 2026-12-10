package io.legado.app.core.host.inkchromeoxide9

/**
 * 闸门分阶只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 丹粉读数，有效区间 [0, 9]
 * @param stage 当前闸门阶段 [0, 2]；贯通瞬间归 0
 * @param completedCount 三级贯通累计次数（stage 到 3 归零并计数）
 * @param scoreMilli 当前综合分（1000 * stage + v / 10，Int 整除）
 */
data class ChalkGateStageModel(
    val chalk: Int = 0,
    val stage: Int = 0,
    val completedCount: Int = 0,
    val scoreMilli: Int = 0,
)

/**
 * 闸门分阶事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkGateStageEvent.Reset，不带括号。
 */
sealed class ChalkGateStageEvent {

    /** 提交一次丹粉读数；越界钳制到区间内，钳制后再算 v。 */
    data class Submit(val chalk: Int) : ChalkGateStageEvent()

    /** 回到全零初始态（stage、completedCount 一并清零）。 */
    object Reset : ChalkGateStageEvent()
}
