package io.legado.app.core.host.strikeweight

/**
 * 双权重排序（strikeweight）数据模型。
 * 口径：按叩击响度与耗铜双权重给铺首次排序，输出 TopK 与逐条贡献分解；
 * 两套权重方案可切：均衡 / 省铜优先。非法条目剔除留档，不抛异常、不出 null。
 */

/** 权重方案：响度权重与耗铜权重之和恒为 1，便于贡献占比直接对照。 */
enum class WeightScheme(
    val label: String,
    val loudWeight: Double,
    val copperWeight: Double
) {
    BALANCED("均衡", 0.5, 0.5),          // 响度与省铜各半，适用于常规选型
    SAVE_COPPER("省铜优先", 0.3, 0.7)   // 加重耗铜权重，适用于料紧需控铜的批次
}

/** 铺首候选：loudness 为叩击响度 0–100 分，copperG 为单件耗铜克数。 */
data class StrikeWeightItem(
    val id: String,
    val loudness: Double,
    val copperG: Double
)

/**
 * 排序条目：含归一化后的响度、省铜度、综合得分与两段贡献占比。
 * loudShare + copperShare 应等于 1（得分非零时），供台账核对权重去向。
 */
data class StrikeWeightEntry(
    val itemId: String,
    val loudNorm: Double,
    val copperScore: Double,
    val copperG: Double,
    val score: Double,
    val loudShare: Double,
    val copperShare: Double,
    val rank: Int
)

/** 排序结果：全量条目、TopK 条目、被剔除条目标识与方案备注。 */
data class StrikeWeightResult(
    val scheme: WeightScheme,
    val entries: List<StrikeWeightEntry>,
    val topK: List<StrikeWeightEntry>,
    val totalItems: Int,
    val excluded: List<String>,
    val note: String
)

// 响度合法区间：0–100 分；耗铜须为非负克数。
const val LOUD_MIN = 0.0
const val LOUD_MAX = 100.0
// 占比比对容差：两段占比之和与 1 的偏差在此内视为闭合。
const val SHARE_EPS = 1e-9
