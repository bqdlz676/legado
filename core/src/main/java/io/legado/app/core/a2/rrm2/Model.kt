package io.legado.app.core.a2.rrm2

/**
 * rrm2 辅助件：多路榜单来源、命中回执、跨榜去重取最优名次、三态标记。
 *
 * 本包自声明三态，不跨包引用；与既有 merge2 / rank2 / graphrank2 / recall2 的排名合并实现并存作对照。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 单榜直出，无跨榜推定、无空榜钳制、无非法口径。
 * - [ASSUMED] 推定态：同一 id 在两路及以上榜单出现，跨榜对齐合并，最优名次取最小名次号。
 * - [CLAMPED] 钳制态：存在空榜（缺侧），缺侧不参与计分，按在位榜单收口。
 * - [INVALID] 非法态：全部榜单为空；或 k 常数非正；或任一路权重为负。
 */
enum class Rrm2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单路候选榜单：有序 id 列表（名次 1 起），与该路权重。
 *
 * @param items 有序候选 id，越靠前名次越高
 * @param weight 该路权重，非负
 */
data class Rrm2Source2(val items: List<String>, val weight: Double)

/**
 * 命中回执：一个 id 在合并结果中的聚合得分、最优名次与出现来源。
 *
 * @param id 候选标识
 * @param score 多路 RRF 得分 Σ w_i/(k+rank_i)
 * @param bestRank 跨榜最优名次（最小名次号，1 起）
 * @param sources 命中榜单路数
 * @param sourceRanks 各命中路 (来源序号, 名次 1 起)，按来源序号稳定排序
 */
data class Rrm2Hit2(
    val id: String,
    val score: Double,
    val bestRank: Int,
    val sources: Int,
    val sourceRanks: List<Pair<Int, Int>>,
)

/**
 * RRM 合并结果回执。
 *
 * @param hits 合并后有序命中（得分降序；同分按首次出现来源序号、名次稳定保序）
 * @param k 倒数名次常数
 * @param sourceCount 入账榜单路数
 * @param mergedCount 跨榜合并（两路及以上命中）的候选数
 * @param missingSources 空榜路数
 * @param mark 整份三态标记
 */
data class Rrm2Result2(
    val hits: List<Rrm2Hit2>,
    val k: Int,
    val sourceCount: Int,
    val mergedCount: Int,
    val missingSources: Int,
    val mark: Rrm2Mark2,
)
