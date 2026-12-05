package io.legado.app.core.a2.agg2

/**
 * agg2 辅助件：投票选票、聚合条目、并列名次口径、加权求和回执、三态标记。
 *
 * 本包自声明三态，不跨包引用；与既有 stat2/Aggregate、rank2/Score、complete2/CompleteScorer
 * 的评分聚合实现并存作对照。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 正常聚合，无并列推定、无尾部截断、无非法口径。
 * - [ASSUMED] 推定态：存在得分并列，并列项取同一名次（竞赛名次），同组人数留痕。
 * - [CLAMPED] 钳制态：结果按 topK 截断尾部，被截除条目数留痕。
 * - [INVALID] 非法态：选票为空、单张选票为空、topK 非正、加权求和两侧长度不符或权重为负。
 */
enum class Agg2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 选票条目：候选 id 在一张选票中的名次（1 起）。
 */
data class Agg2Ballot2(val id: String, val rank: Int)

/**
 * 聚合条目：得分、竞赛名次与并列同组人数。
 *
 * @param id 候选标识
 * @param score 聚合得分
 * @param rank 竞赛名次（1 起；并列同名次，后续跳档）
 * @param tieGroup 并列同组人数（1 表示无并列）
 */
data class Agg2Item2(
    val id: String,
    val score: Double,
    val rank: Int,
    val tieGroup: Int,
)

/**
 * 聚合结果回执。
 *
 * @param items 聚合后有序条目（得分降序；同分按 id 字典序稳定保序）
 * @param mark 整份三态标记
 * @param ballotCount 入账选票张数
 * @param truncated 被 topK 截除的条目数
 * @param tieGroups 并列同组（人数 ≥ 2）的组数
 */
data class Agg2Result2(
    val items: List<Agg2Item2>,
    val mark: Agg2Mark2,
    val ballotCount: Int,
    val truncated: Int,
    val tieGroups: Int,
)

/**
 * 加权求和回执。
 *
 * @param total Σ w_i·v_i
 * @param weightSum Σ w_i
 * @param mark 校验标记；INVALID 时 total / weightSum 占位 0
 */
data class Agg2Weighted2(val total: Double, val weightSum: Double, val mark: Agg2Mark2)
