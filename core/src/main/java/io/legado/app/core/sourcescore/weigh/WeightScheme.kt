package io.legado.app.core.sourcescore.weigh

/**
 * 归一后的权重方案（三项和为 1），纯数据。
 *
 * @param wSuccess 成功率权重（归一后）
 * @param wLatency 时延权重（归一后）
 * @param wCompleteness 完整度权重（归一后）
 * @param uniformFallback 原始权重全非正 → 回退均权（各 1/3）的留痕标记；
 * 便于上层向用户解释「为何三项等权」
 * @param rawSum 归一前原始权重之和（负值已夹紧为 0）；全零回退时为 0.0
 */
data class WeightScheme(
    val wSuccess: Double,
    val wLatency: Double,
    val wCompleteness: Double,
    val uniformFallback: Boolean,
    val rawSum: Double,
)
