package io.legado.app.core.host.sieveweight

/**
 * 双权重批次排序模型。
 * 口径：按净度与损失率双权重打分，净度段为正贡献、损失段为负贡献，
 * 输出 TopK 与逐条贡献分解；两套权重方案可切换对照。
 */

/** 权重方案：purityWeight 与 lossWeight 之和为 1，保证总分落在同一可比尺度。 */
enum class WeightScheme(
    val code: String,
    val label: String,
    val purityWeight: Double,
    val lossWeight: Double
) {
    /** 均衡方案：净度六成、损失四成，日常批次归档默认使用。 */
    BALANCED("balanced", "均衡", 0.6, 0.4),

    /** 净度优先方案：净度八成、损失两成，精选批次挑选用，净度差异被放大。 */
    PURITY_FIRST("purity_first", "净度优先", 0.8, 0.2)
}

/** 待排序批次：id 为批次编号，净度与损失率均为百分数。 */
data class BatchRecord(
    val id: String,
    val purityPct: Double,
    val lossRatePct: Double
)

/** 贡献分解：净度段、损失段与合计分；损失段记负值，便于复盘扣分来源。 */
data class ScoreBreakdown(
    val purityContrib: Double,
    val lossContrib: Double,
    val total: Double
)

/** 排行条目：保留原批次、分解与从 1 起编的名次。 */
data class RankEntry(
    val record: BatchRecord,
    val breakdown: ScoreBreakdown,
    val rank: Int
)

/** 批次汇总：两套方案的平均分与净度、损失均值，供方案对照报表。 */
data class WeightSummary(
    val count: Int,
    val avgPurity: Double,
    val avgLoss: Double,
    val avgScoreBalanced: Double,
    val avgScorePurityFirst: Double
)

/** 合格判定结果：是否达标与未达标原因，原因键固定便于筛表。 */
data class QualifiedRecord(
    val record: BatchRecord,
    val qualified: Boolean,
    val reason: String
)

/** 方案对照条目：同一条记录在两套方案下的总分、差值与占优方案。 */
data class SchemeComparison(
    val id: String,
    val balancedTotal: Double,
    val purityFirstTotal: Double,
    val gap: Double,
    val leader: WeightScheme
)

/** 合格门槛常量：净度下限与损失上限集中放置，调门槛只改本对象。 */
object QualifyRule {
    /** 净度下限：达到该值才进入精选候选。 */
    const val PURITY_FLOOR = 85.0

    /** 损失上限：高于该值不入选，无论净度多高。 */
    const val LOSS_CEILING = 10.0
}
