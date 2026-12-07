package io.legado.app.core.host.grindbevelweight

/**
 * 双权重剑品排序数据模型（grindbevelweight）。
 * 口径：硬度（HRC）与锻打工时双信号加权，输出 TopK 与逐条贡献分解。
 * 工时在这里视作打磨精炼程度的正向信号：工时越足，刃口处理越细，故一并入权重。
 */

/** 权重方案：均衡 / 硬度优先。权重写死在枚举上，便于切换时不散落各处。 */
enum class WeightScheme(
    val hardnessWeight: Double,
    val laborWeight: Double,
    val label: String
) {
    BALANCED(0.50, 0.50, "均衡"),
    HARDNESS_FIRST(0.80, 0.20, "硬度优先");

    /** 权重和恒为 1，归一化时不需要再除一次；调用方只读这一对系数。 */
    fun isNormalized(): Boolean =
        hardnessWeight + laborWeight == 1.0
}

/** 参评剑坯：编号、硬度 HRC、锻打工时（小时）。 */
data class SwordEntry(
    val id: String,
    val hardnessHrc: Double,
    val laborHours: Double
)

/** 排序后单行：得分、硬度贡献占比、工时贡献占比、名次。 */
data class RankedRow(
    val entry: SwordEntry,
    val score: Double,
    val hardnessShare: Double,
    val laborShare: Double,
    val rank: Int
)

/** 排序报告：方案、取前几名、行列表、被剔除的无效条目数。 */
data class RankReport(
    val rows: List<RankedRow>,
    val scheme: WeightScheme,
    val k: Int,
    val invalidCount: Int
)

/** 排序区间常量：硬度与工时的合法上下界，越界条目不进入排名。 */
object RankBounds {
    const val MIN_HARDNESS = 20.0
    const val MAX_HARDNESS = 70.0
    const val MIN_LABOR_HOURS = 0.0
    const val MAX_LABOR_HOURS = 500.0
}

/** 单条归一化画像：归一后的硬度、工时，以及两套原始贡献量。 */
data class RankProfile(
    val entry: SwordEntry,
    val normalizedHardness: Double,
    val normalizedLabor: Double,
    val hardnessContribution: Double,
    val laborContribution: Double
)

/** 方案间名次差：同一编号在两套方案下的名次与变化量。 */
data class RankDelta(
    val id: String,
    val rankBalanced: Int,
    val rankHardnessFirst: Int,
    val delta: Int
)

/** 得分档阈值：高/中/低三档切分点，写死避免展示层反复比较。 */
object ScoreTiers {
    const val HIGH = 0.75
    const val MID = 0.45
}
