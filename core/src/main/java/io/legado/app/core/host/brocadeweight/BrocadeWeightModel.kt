package io.legado.app.core.host.brocadeweight

/**
 * brocadeweight 包：按用丝量与染色成本双权重给纹样排序，输出 TopK 与贡献分解。
 * 两套权重可切：偏用丝、偏染色、对半；排序只做纯计算，不触碰存储与网络。
 */

/** 权重档位：用丝优先、染色优先、均衡；权重数值在 Host 内写死，避免外部随意改动比例。 */
enum class WeightMode(val display: String) {
    SILK_FIRST("用丝优先"),
    DYE_FIRST("染色优先"),
    BALANCED("均衡")
}

/** 纹样条目：id 为纹样标识；silkUsage 为用丝量，dyeCost 为染色成本，均非负。 */
data class BrocadeItem(
    val id: String,
    val silkUsage: Double,
    val dyeCost: Double
)

/**
 * 排序后条目：silkPart / dyePart 为两项各自的加权贡献，total 为二者之和。
 * rank 从 1 开始；贡献分解保留在条目里，便于界面逐项高亮而不必回算。
 */
data class RankedEntry(
    val rank: Int,
    val id: String,
    val silkPart: Double,
    val dyePart: Double,
    val total: Double
)

/** 排序结果：entries 为 TopK；invalidCount 为被剔除的非法条目数。 */
data class RankResult(
    val entries: List<RankedEntry>,
    val invalidCount: Int,
    val mode: WeightMode
)

/** 批量统计：用丝总量、成本总量、平均总分、最高分项，供纹样库概览使用。 */
data class BrocadeWeightStatsSummary(
    val itemCount: Int,
    val totalSilk: Double,
    val totalDye: Double,
    val averageTotal: Double,
    val topId: String?
)

/** 分值档位：把总分切成三档，供纹样列表按档配徽标，不把连续分直接怼给界面。 */
enum class WeightTier(val label: String) {
    LIGHT("轻样"),
    MID("中样"),
    HEAVY("重样")
}

/** 排序概览：首条与末条标识、分值跨度、被剔除数量，供列表头部一次性展示。 */
data class RankOverview(
    val rankCount: Int,
    val topId: String?,
    val bottomId: String?,
    val scoreSpan: Double,
    val invalidCount: Int
)

/** 权重规则常量：档位比例在 Host 内使用，阈值集中在此便于统一调整档线。 */
object BrocadeWeightRule {
    const val TIER_LIGHT = 0.34
    const val TIER_HEAVY = 0.67
    const val DEFAULT_K = 10
}
