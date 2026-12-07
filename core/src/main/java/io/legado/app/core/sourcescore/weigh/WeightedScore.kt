package io.legado.app.core.sourcescore.weigh

/**
 * 加权总分与分项快照，纯数据。
 *
 * @param total 加权总分 0..1；非有限输入夹紧到区间内
 * @param success 成功率分项（透传夹紧后的分值，不归一改动）
 * @param latency 时延分项（透传夹紧后的分值）
 * @param completeness 完整度分项（透传夹紧后的分值）
 * @param scheme 本次采用的权重方案（含均权回退留痕）
 */
data class WeightedScore(
    val total: Double,
    val success: Double,
    val latency: Double,
    val completeness: Double,
    val scheme: WeightScheme,
)
