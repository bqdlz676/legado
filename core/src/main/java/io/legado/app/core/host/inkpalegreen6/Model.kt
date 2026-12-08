package io.legado.app.core.host.inkpalegreen6

/**
 * 粉痕与洗染只读状态（滞回带记忆）。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param chalk 粉痕读数，有效区间 [0, 9]
 * @param wash 洗染读数，有效区间 [0, 2]
 * @param matte 哑光滞回标记：2*chalk>=13 置真，2*chalk<10 回落转假，中间保持
 * @param rich 丰润滞回标记：2*chalk*wash>=10 置真，2*chalk*wash<7 回落转假，中间保持
 */
data class ChalkWashHysteresisModel(
    val chalk: Int = 0,
    val wash: Int = 0,
    val matte: Boolean = false,
    val rich: Boolean = false,
)
