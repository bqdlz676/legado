package io.legado.app.core.host.inkpalegreen14

/**
 * 粉笔曲率翻转只读状态。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 粉笔样本读数，有效区间 [0, 9]
 * @param flip 最近一次入窗是否构成曲率翻转（1 翻转 / 0 未翻转）
 * @param flipCount 累计翻转次数
 */
data class ChalkCurvatureModel(
    val chalk: Int = 0,
    val flip: Int = 0,
    val flipCount: Int = 0,
)

/**
 * 粉笔曲率样本事件族。
 *
 * 为什么 sealed：事件类型在编译期封闭，dispatch 的 when 分支穷尽；
 * Reset 为 object 单例，引用处写 ChalkCurvatureEvent.Reset，不带括号。
 */
sealed class ChalkCurvatureEvent {

    /** 投递一个粉笔样本；原值先钳到 [0,9]，再以钳后值入窗。 */
    data class Fit(val chalk: Int) : ChalkCurvatureEvent()

    /** 清空样本窗口与累计翻转计数，回到全零初始态。 */
    object Reset : ChalkCurvatureEvent()
}
