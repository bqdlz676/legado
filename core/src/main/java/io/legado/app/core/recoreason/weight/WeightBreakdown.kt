package io.legado.app.core.recoreason.weight

/**
 * 归因守恒标记：区分「因子贡献合计与总分吻合」与「存在未归因差额」。纯标签枚举。
 *
 * 为什么守恒状态要单列：上层展示归因条时，失衡差额必须显式挂到「其他未归因」
 * 项上，不能静默摊到各因子；回放时按标记统计失衡候选占比。
 */
enum class WeightMark {

    /** 因子贡献合计与总分之差在容差内，归因守恒。 */
    BALANCED,

    /** 差额超出容差；回执已把差额挂到 [WeightAttribution.RESIDUAL_KEY] 兜底因子。 */
    UNBALANCED,

    /** 输入因子为空：无因子可归因，回执只保留总分与差额留痕。 */
    EMPTY_INPUT,
}

/**
 * 单个因子的归因条目。纯 JVM 只读数据。
 *
 * @param factorKey 因子键；兜底差额项为 [WeightAttribution.RESIDUAL_KEY]
 * @param label 因子可读名；空白已由因子件兜底为因子键
 * @param contribution 贡献分；可负，与入参因子一致
 * @param share 占总分比例；总分为 0 时给 0.0 不除零，符号随贡献分
 */
data class WeightContribution(
    val factorKey: String,
    val label: String,
    val contribution: Double,
    val share: Double,
)

/**
 * 归因结果回执。纯 JVM 只读数据。
 *
 * @param total 被归因的总分；由调用方传入，本件不重算总分
 * @param contributions 归因条目；失衡时末尾追加兜底差额项，合计与总分守恒
 * @param suppressions 负贡献转出的抑制理由；正贡献因子不进此列
 * @param residual 未归因差额 = 总分 - 因子贡献合计；守恒支路为容差内尾差
 * @param balanced 是否守恒（差额在容差内）
 * @param mark 口径标记，见 [WeightMark]
 */
data class WeightBreakdown(
    val total: Double,
    val contributions: List<WeightContribution>,
    val suppressions: List<SuppressionReason>,
    val residual: Double,
    val balanced: Boolean,
    val mark: WeightMark,
)
