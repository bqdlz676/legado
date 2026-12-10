package io.legado.app.core.host.readingchartarium9

/**
 * 阅读图卷死区差分只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheets 卷册读数，有效区间 [0, 40]
 * @param lastDelta 最近一次相对上一采样的差分；首采样无 prev，记 0
 * @param deadbandOut 差分越出死区宽度的残量；死区内（含边界）记 0
 * @param scoreMilli 持平基准 5000，残量每单位 ×100，钳制在 [0, 10000]
 */
data class SheetDeadbandModel(
    val sheets: Int = 0,
    val lastDelta: Int = 0,
    val deadbandOut: Int = 0,
    val scoreMilli: Int = 5000,
)

/**
 * 阅读图卷死区差分事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 SheetDeadbandEvent.Reset，不带括号。
 */
sealed class SheetDeadbandEvent {

    /** 推进一个卷册采样值；越界先钳到域内，再按钳后值算差分。 */
    data class Push(val value: Int) : SheetDeadbandEvent()

    /** 清空上一采样基准（prev）与派生量，回到全零初始态。 */
    object Reset : SheetDeadbandEvent()
}
