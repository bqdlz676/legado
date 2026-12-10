package io.legado.app.core.host.edgeapexweight

/**
 * 双权重排序包的数据模型（edgeapexweight）。
 * 口径：按刃口锐度提升与磨石损耗双权重给每次磨削打分排序，
 * 权重方案两档可切；模型层只承载字段与方案常量，不做计算。
 */

// 锐度提升合法区间下限：低于 0 视为登记错误，归一化时截到 0。
const val WEAK_GAIN_MIN = 0.0

// 锐度提升合法区间上限：满分 100，超过 100 的增益不采信。
const val WEAK_GAIN_MAX = 100.0

// 磨石损耗合法区间下限：0 表示零损耗。
const val WEAK_WEAR_MIN = 0.0

// 磨石损耗合法区间上限：1 表示磨石耗损一成口径的满值，超 1 按满值截。
const val WEAK_WEAR_MAX = 1.0

/**
 * 权重方案。
 * sharpWeight：锐度提升在得分中的正权重；wearWeight：损耗在得分中的负权重。
 * 两方案权重写死，不在运行时调参，保证两套排名可复现、可对照。
 */
enum class WeightScheme(
    val label: String,
    val sharpWeight: Double,
    val wearWeight: Double
) {
    // 均衡方案：锐度与损耗六四开，兼顾出刃与护石，默认档位。
    BALANCED("均衡", 0.6, 0.4),
    // 省石优先方案：损耗权重上调到 0.65，锐度权重降到 0.35，
    // 适用条件：磨石存量紧张、宁慢磨也要保石寿的工况。
    SAVING_STONE("省石优先", 0.35, 0.65)
}

/**
 * 单次磨削记录。
 * sharpnessGain：本次磨削带来的锐度提升（0–100）；
 * stoneWear：本次磨削造成的磨石损耗比例（0–1）。
 * label 为工序或磨石标记，排名结果逐条回带，便于追溯。
 */
data class GrindRecord(
    val label: String,
    val sharpnessGain: Double,
    val stoneWear: Double
)

/**
 * 排序后的单条条目。
 * sharpContrib / wearContrib 为两段原始贡献量；sharpShare / wearShare
 * 为两段占比（合计 1），用于把得分拆成锐度段与损耗段讲清楚。
 */
data class WeightedEntry(
    val label: String,
    val score: Double,
    val sharpContrib: Double,
    val wearContrib: Double,
    val sharpShare: Double,
    val wearShare: Double,
    val rank: Int
)

/**
 * 一次 TopK 排序结果。
 * entries 已按得分降序排好并截断到 k；k 大于条目数时保留全部。
 */
data class WeightTopK(
    val scheme: WeightScheme,
    val k: Int,
    val entries: List<WeightedEntry>
)

// 名次并列容差（得分差）：小于此值视为同档，展示时不强行拉开名次。
const val RANK_TIE_TOLERANCE = 1e-9

/**
 * 单方案汇总报告。
 * 平均值、两段贡献合计与正分条数一次带出，供方案对照页直接渲染。
 */
data class SchemeReport(
    val scheme: WeightScheme,
    val averageScore: Double,
    val totalSharpContrib: Double,
    val totalWearContrib: Double,
    val positiveCount: Int
)

// 高损耗阈值：归一化损耗达到此值即视为护石重点关注条目。
const val HIGH_WEAR_THRESHOLD = 0.6

/**
 * 两条目名次对照：同标签在两方案下的名次与是否同位。
 * 适用条件：方案一致性展示逐条展开时使用。
 */
data class RankPair(
    val label: String,
    val balancedRank: Int,
    val savingRank: Int,
    val sameRank: Boolean
)
